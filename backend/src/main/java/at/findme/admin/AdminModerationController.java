package at.findme.admin;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import at.findme.abuse.AbuseReport;
import at.findme.abuse.AbuseReportRepository;
import at.findme.common.audit.AuditService;
import at.findme.common.error.ApiException;
import at.findme.common.security.AppUserPrincipal;
import at.findme.conversation.Conversation;
import at.findme.conversation.ConversationRepository;
import at.findme.qr.QrCode;
import at.findme.qr.QrCodeRepository;
import at.findme.user.AccountService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Missbrauchsmanagement (Kap. 7.3). Private Nachrichten sind nicht routinemäßig einsehbar:
 * Der Zugriff auf eine gemeldete Konversation erfordert eine Begründung, ist an die Rolle
 * ADMIN oder MODERATOR (mit 2FA) gebunden und wird vollständig protokolliert.
 */
@RestController
@RequestMapping("/api/admin/moderation")
@Tag(name = "Administration – Moderation")
public class AdminModerationController {

    private static final Set<String> STATUSES = Set.of("OPEN", "IN_REVIEW", "RESOLVED", "REJECTED");

    public record ReportUpdate(String status, @Size(max = 2000) String resolutionNote, Boolean assignToMe) {
    }

    public record AccessRequest(@NotBlank @Size(min = 10, max = 1000) String reason) {
    }

    public record ActionRequest(@NotBlank String action, @NotBlank @Size(max = 1000) String reason) {
    }

    private final AbuseReportRepository reports;
    private final ConversationRepository conversations;
    private final QrCodeRepository codes;
    private final AccountService accounts;
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public AdminModerationController(AbuseReportRepository reports, ConversationRepository conversations,
                                     QrCodeRepository codes, AccountService accounts, JdbcTemplate jdbc, AuditService audit) {
        this.reports = reports;
        this.conversations = conversations;
        this.codes = codes;
        this.accounts = accounts;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @GetMapping("/reports")
    public List<Map<String, Object>> list(@RequestParam(required = false) String status) {
        AdminQueries w = new AdminQueries();
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            w.and("a.status = ?", status);
        }
        return jdbc.queryForList("select a.id, a.reporter_kind, a.reason, a.status, a.created_at, a.updated_at, a.resolved_at, "
                + "a.conversation_id, a.message_id, a.qr_code_id, a.item_id, i.name as item_name, u.email as owner_email, "
                + "au.email as assigned_to "
                + "from abuse_reports a left join items i on i.id = a.item_id left join users u on u.id = i.owner_id "
                + "left join users au on au.id = a.assigned_to" + w.where() + " order by a.created_at desc limit 500", w.args());
    }

    @GetMapping("/reports/{id}")
    public Map<String, Object> detail(@PathVariable long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("select a.*, i.name as item_name, i.owner_id, u.email as owner_email, "
                + "u.status as owner_status, q.token as qr_token, q.status as qr_status, c.status as conversation_status, "
                + "(select count(*) from messages m where m.conversation_id = a.conversation_id) as message_count "
                + "from abuse_reports a left join items i on i.id = a.item_id left join users u on u.id = i.owner_id "
                + "left join qr_codes q on q.id = a.qr_code_id left join conversations c on c.id = a.conversation_id "
                + "where a.id = ?", id);
        if (rows.isEmpty()) {
            throw ApiException.notFound();
        }
        Map<String, Object> out = new LinkedHashMap<>(rows.get(0));
        out.put("accessLog", jdbc.queryForList("select actor_email, action, reason, created_at from audit_logs "
                + "where target_type = 'ABUSE_REPORT' and target_id = ? order by created_at", String.valueOf(id)));
        return out;
    }

    @PatchMapping("/reports/{id}")
    @Transactional
    public Map<String, Object> update(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable long id,
                                      @Valid @RequestBody ReportUpdate req) {
        AbuseReport r = reports.findById(id).orElseThrow(ApiException::notFound);
        if (req.status() != null) {
            if (!STATUSES.contains(req.status())) {
                throw ApiException.badRequest("INVALID_STATUS", "Unbekannter Status");
            }
            r.setStatus(req.status());
            r.setResolvedAt("RESOLVED".equals(req.status()) || "REJECTED".equals(req.status()) ? Instant.now() : null);
        }
        if (req.resolutionNote() != null) {
            r.setResolutionNote(req.resolutionNote());
        }
        if (Boolean.TRUE.equals(req.assignToMe())) {
            r.setAssignedTo(admin.getId());
        }
        audit.admin(admin, "REPORT_UPDATED", "ABUSE_REPORT", id, req.resolutionNote(), "status=" + r.getStatus());
        return detail(id);
    }

    /** Zweckgebundener, protokollierter Zugriff auf die gemeldete Konversation. */
    @PostMapping("/reports/{id}/access")
    @Transactional
    public Map<String, Object> access(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable long id,
                                      @Valid @RequestBody AccessRequest req) {
        AbuseReport r = reports.findById(id).orElseThrow(ApiException::notFound);
        if (r.getConversationId() == null) {
            throw ApiException.badRequest("NO_CONVERSATION", "Diese Meldung bezieht sich auf keine Konversation");
        }
        audit.admin(admin, "REPORTED_CONVERSATION_ACCESSED", "ABUSE_REPORT", id, req.reason(),
                "conversation=" + r.getConversationId());
        if ("OPEN".equals(r.getStatus())) {
            r.setStatus("IN_REVIEW");
            r.setAssignedTo(admin.getId());
        }
        return Map.of(
                "conversationId", r.getConversationId(),
                "messages", jdbc.queryForList("select m.id, m.sender, m.body, m.latitude, m.longitude, m.reported, m.created_at, "
                        + "(select count(*) from attachments a where a.message_id = m.id) as attachments "
                        + "from messages m where m.conversation_id = ? order by m.created_at, m.id", r.getConversationId()));
    }

    /** Maßnahmen: Code deaktivieren, Konversation schließen, Eigentümer sperren (nur ADMIN). */
    @PostMapping("/reports/{id}/actions")
    @Transactional
    public Map<String, Object> action(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable long id,
                                      @Valid @RequestBody ActionRequest req) {
        AbuseReport r = reports.findById(id).orElseThrow(ApiException::notFound);
        String action = req.action().toUpperCase();
        switch (action) {
            case "DEACTIVATE_QR" -> {
                if (r.getQrCodeId() == null) {
                    throw ApiException.badRequest("NO_QR", "Kein QR-Code zugeordnet");
                }
                QrCode q = codes.findById(r.getQrCodeId()).orElseThrow(ApiException::notFound);
                q.deactivate("ADMIN");
            }
            case "CLOSE_CONVERSATION" -> {
                if (r.getConversationId() == null) {
                    throw ApiException.badRequest("NO_CONVERSATION", "Keine Konversation zugeordnet");
                }
                Conversation c = conversations.findById(r.getConversationId()).orElseThrow(ApiException::notFound);
                if (c.isOpen()) {
                    c.close("ADMIN");
                    jdbc.update("insert into messages (conversation_id, sender, body) values (?, 'SYSTEM', ?)", c.getId(),
                            "Diese Konversation wurde von FindMe beendet.");
                }
            }
            case "BLOCK_OWNER" -> {
                if (!admin.effectiveRole("ADMIN")) {
                    throw ApiException.forbidden("ADMIN_REQUIRED", "Nur Administratoren dürfen Benutzer sperren");
                }
                Long ownerId = r.getItemId() == null ? null
                        : jdbc.queryForObject("select owner_id from items where id = ?", Long.class, r.getItemId());
                if (ownerId == null) {
                    throw ApiException.badRequest("NO_OWNER", "Kein Eigentümer ermittelbar");
                }
                accounts.block(ownerId, req.reason());
            }
            default -> throw ApiException.badRequest("INVALID_ACTION", "Unbekannte Maßnahme");
        }
        audit.admin(admin, "REPORT_ACTION_" + action, "ABUSE_REPORT", id, req.reason(), null);
        return detail(id);
    }
}
