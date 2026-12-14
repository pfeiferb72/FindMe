package at.findme.admin;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import at.findme.common.audit.AuditService;
import at.findme.common.error.ApiException;
import at.findme.common.security.AppUserPrincipal;
import at.findme.common.settings.SettingsService;
import at.findme.notification.EmailTemplateService;
import at.findme.notification.MailService;
import at.findme.notification.NotificationService;
import at.findme.notification.NotificationType;
import at.findme.retention.RetentionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Statistik, Systemkonfiguration, Vorlagen, Protokolle (Kap. 7.4, 7.5, ADM09, SEC10). */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Administration – System")
public class AdminSystemController {

    public record SettingsUpdate(@NotNull Map<String, String> values) {
    }

    public record TemplateUpdate(@NotBlank @Size(max = 200) String subject, @NotBlank @Size(max = 20000) String body) {
    }

    public record TestMail(@NotBlank @jakarta.validation.constraints.Email @Size(max = 320) String to) {
    }

    public record SystemMessage(@NotBlank @Size(max = 200) String title, @NotBlank @Size(max = 1000) String message,
                                boolean sendEmail) {
    }

    private final JdbcTemplate jdbc;
    private final SettingsService settings;
    private final EmailTemplateService templates;
    private final NotificationService notifications;
    private final RetentionService retention;
    private final AuditService audit;
    private final MailService mail;

    public AdminSystemController(JdbcTemplate jdbc, SettingsService settings, EmailTemplateService templates,
                                 NotificationService notifications, RetentionService retention, AuditService audit,
                                 MailService mail) {
        this.mail = mail;
        this.jdbc = jdbc;
        this.settings = settings;
        this.templates = templates;
        this.notifications = notifications;
        this.retention = retention;
        this.audit = audit;
    }

    private long count(String sql) {
        Long n = jdbc.queryForObject(sql, Long.class);
        return n == null ? 0 : n;
    }

    @GetMapping("/statistics")
    public Map<String, Object> statistics() {
        return Map.ofEntries(
                Map.entry("users", count("select count(*) from users")),
                Map.entry("activeUsers", count("select count(*) from users where status = 'ACTIVE'")),
                Map.entry("blockedUsers", count("select count(*) from users where status = 'BLOCKED'")),
                Map.entry("items", count("select count(*) from items where deleted_at is null")),
                Map.entry("lostItems", count("select count(*) from items where deleted_at is null and lost_status = 'LOST'")),
                Map.entry("qrCodes", count("select count(*) from qr_codes")),
                Map.entry("unassignedStockCodes", count("select count(*) from qr_codes where status = 'UNASSIGNED'")),
                Map.entry("qrScans", count("select coalesce(sum(scan_count), 0) from qr_codes")),
                Map.entry("qrScansLast30Days", count("select count(*) from scan_events where device_class <> 'BOT' and scanned_at > now() - interval '30 days'")),
                Map.entry("successfulReturns", count("select count(*) from items where returned_at is not null")),
                Map.entry("openConversations", count("select count(*) from conversations where status = 'OPEN'")),
                Map.entry("openReports", count("select count(*) from abuse_reports where status in ('OPEN', 'IN_REVIEW')")),
                Map.entry("usersPerMonth", jdbc.queryForList(
                        "select to_char(m, 'YYYY-MM') as month, (select count(*) from users u where date_trunc('month', u.created_at) = m) as count "
                                + "from generate_series(date_trunc('month', now()) - interval '11 months', date_trunc('month', now()), interval '1 month') m order by m")),
                Map.entry("conversationsPerMonth", jdbc.queryForList(
                        "select to_char(m, 'YYYY-MM') as month, (select count(*) from conversations c where date_trunc('month', c.created_at) = m) as count "
                                + "from generate_series(date_trunc('month', now()) - interval '11 months', date_trunc('month', now()), interval '1 month') m order by m")));
    }

    @GetMapping("/settings")
    public List<SettingsService.Setting> settings() {
        return settings.all();
    }

    @PatchMapping("/settings")
    @Transactional
    public List<SettingsService.Setting> updateSettings(@AuthenticationPrincipal AppUserPrincipal admin,
                                                        @Valid @RequestBody SettingsUpdate req) {
        List<String> changed = settings.update(req.values(), admin.getId());
        if (!changed.isEmpty()) {
            audit.admin(admin, "SETTINGS_CHANGED", "SYSTEM_SETTINGS", null, null, String.join(",", changed));
        }
        return settings.all();
    }

    @GetMapping("/email-templates")
    public List<EmailTemplateService.Template> emailTemplates() {
        return templates.all();
    }

    @PutMapping("/email-templates/{code}/{language}")
    @Transactional
    public EmailTemplateService.Template updateTemplate(@AuthenticationPrincipal AppUserPrincipal admin,
                                                        @PathVariable String code, @PathVariable String language,
                                                        @Valid @RequestBody TemplateUpdate req) {
        if (!code.matches("[A-Z_]{2,40}") || !language.matches("[a-z]{2}")) {
            throw ApiException.badRequest("INVALID_TEMPLATE", "Ungültiger Vorlagencode oder Sprache");
        }
        templates.save(code, language, req.subject(), req.body());
        audit.admin(admin, "EMAIL_TEMPLATE_CHANGED", "EMAIL_TEMPLATE", code + "/" + language, null, null);
        return templates.find(code, language).orElseThrow(ApiException::notFound);
    }

    @GetMapping("/audit-logs")
    public List<Map<String, Object>> auditLogs(@RequestParam(required = false) String action,
                                               @RequestParam(required = false) Integer page) {
        AdminQueries w = new AdminQueries();
        if (action != null && !action.isBlank()) {
            w.and("action = ?", action);
        }
        int size = 100;
        return jdbc.queryForList("select id, actor_email, action, target_type, target_id, reason, details, created_at "
                + "from audit_logs" + w.where() + " order by created_at desc limit ? offset ?",
                w.args(size, AdminQueries.offset(page, size)));
    }

    @GetMapping("/security-events")
    public List<Map<String, Object>> securityEvents(@RequestParam(required = false) String type,
                                                    @RequestParam(required = false) Integer page) {
        AdminQueries w = new AdminQueries();
        if (type != null && !type.isBlank()) {
            w.and("e.event_type = ?", type);
        }
        int size = 100;
        return jdbc.queryForList("select e.id, e.event_type, e.user_id, u.email, e.ip_hash, e.details, e.created_at "
                + "from security_events e left join users u on u.id = e.user_id" + w.where()
                + " order by e.created_at desc limit ? offset ?", w.args(size, AdminQueries.offset(page, size)));
    }

    /** Systemnachricht an alle aktiven Benutzer (Ereignis „Systemnachricht“, Kap. 5.8). */
    @PostMapping("/system-message")
    @Transactional
    public Map<String, Integer> systemMessage(@AuthenticationPrincipal AppUserPrincipal admin,
                                              @Valid @RequestBody SystemMessage req) {
        List<Long> ids = jdbc.queryForList("select id from users where status = 'ACTIVE'", Long.class);
        for (Long id : ids) {
            notifications.notifyUser(id, NotificationType.SYSTEM_MESSAGE, req.title(), req.title(), req.message(), null,
                    req.sendEmail() ? "SYSTEM_MESSAGE" : null, Map.of("title", req.title(), "message", req.message()));
        }
        audit.admin(admin, "SYSTEM_MESSAGE_SENT", "SYSTEM", null, req.title(), "recipients=" + ids.size());
        return Map.of("recipients", ids.size());
    }

    /** Test des E-Mail-Versands mit der aktuellen SMTP-Konfiguration. */
    @PostMapping("/test-mail")
    public Map<String, Object> testMail(@AuthenticationPrincipal AppUserPrincipal admin, @Valid @RequestBody TestMail req) {
        var error = mail.sendTest(req.to());
        audit.admin(admin, "TEST_MAIL_SENT", "SYSTEM", null, null, error.isEmpty() ? "ok" : "failed");
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("sent", error.isEmpty());
        result.put("server", mail.serverDescription());
        error.ifPresent(e -> result.put("error", e));
        return result;
    }

    @PostMapping("/retention/run")
    public Map<String, Integer> runRetention(@AuthenticationPrincipal AppUserPrincipal admin) {
        Map<String, Integer> result = retention.run();
        jdbc.update("insert into audit_logs (actor_user_id, actor_email, action, target_type, details) values (?, ?, 'RETENTION_RUN', 'SYSTEM', ?)",
                admin.getId(), admin.getEmail(), result.toString());
        return result;
    }
}
