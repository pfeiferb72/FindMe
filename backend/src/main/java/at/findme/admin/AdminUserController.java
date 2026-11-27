package at.findme.admin;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import at.findme.common.audit.AuditService;
import at.findme.common.error.ApiException;
import at.findme.common.security.AppUserPrincipal;
import at.findme.common.security.SessionService;
import at.findme.plan.PlanService;
import at.findme.user.AccountService;
import at.findme.user.DataExportService;
import at.findme.user.Role;
import at.findme.user.RoleRepository;
import at.findme.user.User;
import at.findme.user.UserRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Benutzerverwaltung durch den Betreiber (ADM01–ADM09). Alle Änderungen werden protokolliert. */
@RestController
@RequestMapping("/api/admin/users")
@Tag(name = "Administration – Benutzer")
public class AdminUserController {

    public record StatusChange(@NotBlank String action, @Size(max = 500) String reason) {
    }

    public record RolesChange(@NotNull Set<String> roles, @Size(max = 500) String reason) {
    }

    public record LimitsChange(Integer itemLimitOverride, boolean clearOverride, @Size(max = 30) String planCode,
                               @Size(max = 500) String reason) {
    }

    public record ReasonRequest(@NotBlank @Size(max = 1000) String reason) {
    }

    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private final RoleRepository roles;
    private final AccountService accounts;
    private final PlanService plans;
    private final DataExportService exports;
    private final SessionService sessions;
    private final AuditService audit;
    private final ObjectMapper mapper;

    public AdminUserController(JdbcTemplate jdbc, UserRepository users, RoleRepository roles, AccountService accounts,
                               PlanService plans, DataExportService exports, SessionService sessions,
                               AuditService audit, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.users = users;
        this.roles = roles;
        this.accounts = accounts;
        this.plans = plans;
        this.exports = exports;
        this.sessions = sessions;
        this.audit = audit;
        this.mapper = mapper;
    }

    private static final String USER_COLUMNS = "select u.id, u.email, u.status, u.email_verified_at, u.totp_enabled, "
            + "u.last_login_at, u.created_at, u.item_limit_override, u.blocked_reason, u.deletion_requested_at, "
            + "p.first_name, p.last_name, "
            + "(select string_agg(r.name, ',' order by r.name) from user_roles ur join roles r on r.id = ur.role_id where ur.user_id = u.id) as roles, "
            + "(select pl.code from subscriptions s join plans pl on pl.id = s.plan_id where s.user_id = u.id and s.status = 'ACTIVE' limit 1) as plan, "
            + "(select count(*) from items i where i.owner_id = u.id and i.deleted_at is null) as items "
            + "from users u left join user_profiles p on p.user_id = u.id";

    @GetMapping
    public Map<String, Object> list(@RequestParam(required = false) String q, @RequestParam(required = false) String status,
                                    @RequestParam(required = false) String role, @RequestParam(required = false) Integer page,
                                    @RequestParam(required = false) Integer size) {
        AdminQueries w = new AdminQueries();
        if (q != null && !q.isBlank()) {
            String like = AdminQueries.like(q.trim());
            w.and("lower(u.email) like ? or lower(coalesce(p.first_name, '') || ' ' || coalesce(p.last_name, '')) like ? "
                    + "or cast(u.id as text) = ?", like, like, q.trim());
        }
        if (status != null && !status.isBlank()) {
            w.and("u.status = ?", status);
        }
        if (role != null && !role.isBlank()) {
            w.and("exists (select 1 from user_roles ur join roles r on r.id = ur.role_id where ur.user_id = u.id and r.name = ?)", role);
        }
        int s = AdminQueries.size(size);
        Long total = jdbc.queryForObject("select count(*) from users u left join user_profiles p on p.user_id = u.id" + w.where(),
                Long.class, w.args());
        List<Map<String, Object>> rows = jdbc.queryForList(USER_COLUMNS + w.where() + " order by u.created_at desc limit ? offset ?",
                w.args(s, AdminQueries.offset(page, s)));
        return Map.of("items", rows, "total", total == null ? 0 : total);
    }

    @GetMapping("/{id}")
    @Transactional
    public Map<String, Object> detail(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable long id) {
        List<Map<String, Object>> rows = jdbc.queryForList(USER_COLUMNS + " where u.id = ?", id);
        if (rows.isEmpty()) {
            throw ApiException.notFound();
        }
        Map<String, Object> user = new java.util.LinkedHashMap<>(rows.get(0));
        user.put("qrCodes", jdbc.queryForObject("select count(*) from qr_codes q join items i on i.id = q.item_id where i.owner_id = ?", Long.class, id));
        user.put("conversations", jdbc.queryForObject("select count(*) from conversations where owner_id = ?", Long.class, id));
        user.put("reportsAgainst", jdbc.queryForObject("select count(*) from abuse_reports a join items i on i.id = a.item_id where i.owner_id = ?", Long.class, id));
        user.put("securityEvents", jdbc.queryForList("select event_type, details, created_at from security_events "
                + "where user_id = ? order by created_at desc limit 20", id));
        user.put("items", jdbc.queryForList("select i.id, i.name, i.item_type, i.lost_status, i.active, i.created_at, "
                + "(select count(*) from qr_codes q where q.item_id = i.id) as qr_codes from items i "
                + "where i.owner_id = ? and i.deleted_at is null order by i.created_at desc", id));
        audit.admin(admin, "USER_VIEWED", "USER", id, null, null);
        return user;
    }

    @PostMapping("/{id}/status")
    @Transactional
    public Map<String, Object> status(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable long id,
                                      @Valid @RequestBody StatusChange req) {
        if (id == admin.getId()) {
            throw ApiException.badRequest("SELF_CHANGE", "Das eigene Konto kann hier nicht geändert werden");
        }
        switch (req.action().toUpperCase()) {
            case "ACTIVATE" -> accounts.activate(id);
            case "DEACTIVATE" -> accounts.deactivate(id, req.reason());
            case "BLOCK" -> {
                if (req.reason() == null || req.reason().isBlank()) {
                    throw ApiException.badRequest("REASON_REQUIRED", "Für eine Sperrung ist eine Begründung erforderlich");
                }
                accounts.block(id, req.reason());
            }
            default -> throw ApiException.badRequest("INVALID_ACTION", "Unbekannte Aktion");
        }
        audit.admin(admin, "USER_" + req.action().toUpperCase(), "USER", id, req.reason(), null);
        return detail(admin, id);
    }

    @PutMapping("/{id}/roles")
    @Transactional
    public Map<String, Object> roles(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable long id,
                                     @Valid @RequestBody RolesChange req) {
        User u = users.findById(id).orElseThrow(ApiException::notFound);
        Set<String> wanted = new HashSet<>(req.roles());
        wanted.add(Role.USER);
        if (id == admin.getId() && !wanted.contains(Role.ADMIN)) {
            throw ApiException.badRequest("SELF_DEMOTION", "Die eigene Administratorrolle kann nicht entzogen werden");
        }
        Set<Role> resolved = new HashSet<>();
        for (String r : wanted) {
            resolved.add(roles.findByName(r).orElseThrow(() -> ApiException.badRequest("UNKNOWN_ROLE", "Unbekannte Rolle: " + r)));
        }
        String before = String.join(",", u.roleNames());
        u.getRoles().clear();
        u.getRoles().addAll(resolved);
        users.save(u);
        sessions.invalidateAll(id);
        audit.admin(admin, "USER_ROLES_CHANGED", "USER", id, req.reason(), "vorher=" + before + "; nachher=" + String.join(",", wanted));
        return detail(admin, id);
    }

    @PatchMapping("/{id}/limits")
    @Transactional
    public Map<String, Object> limits(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable long id,
                                      @Valid @RequestBody LimitsChange req) {
        User u = users.findById(id).orElseThrow(ApiException::notFound);
        if (req.clearOverride()) {
            u.setItemLimitOverride(null);
        } else if (req.itemLimitOverride() != null) {
            if (req.itemLimitOverride() < 0 || req.itemLimitOverride() > 100_000) {
                throw ApiException.badRequest("INVALID_LIMIT", "Ungültiges Limit");
            }
            u.setItemLimitOverride(req.itemLimitOverride());
        }
        if (req.planCode() != null && !req.planCode().isBlank()) {
            plans.assign(id, req.planCode(), "Administration");
        }
        audit.admin(admin, "USER_LIMITS_CHANGED", "USER", id, req.reason(),
                "itemLimitOverride=" + u.getItemLimitOverride() + "; plan=" + req.planCode());
        return detail(admin, id);
    }

    /** Unterstützung bei Datenschutzanfragen (ADM08): Auskunft über alle Daten eines Kontos. */
    @PostMapping("/{id}/export")
    @Transactional
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable long id,
                                         @Valid @RequestBody ReasonRequest req) throws Exception {
        users.findById(id).orElseThrow(ApiException::notFound);
        byte[] json = mapper.copy().enable(SerializationFeature.INDENT_OUTPUT).writeValueAsBytes(exports.export(id));
        audit.admin(admin, "USER_DATA_EXPORTED", "USER", id, req.reason(), null);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"findme-export-" + id + ".json\"")
                .contentType(MediaType.APPLICATION_JSON)
                .body(json);
    }

    @PostMapping("/{id}/delete")
    @Transactional
    public Map<String, Object> delete(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable long id,
                                      @Valid @RequestBody ReasonRequest req) {
        if (id == admin.getId()) {
            throw ApiException.badRequest("SELF_CHANGE", "Das eigene Konto kann hier nicht gelöscht werden");
        }
        accounts.requestDeletion(id, "Administration");
        audit.admin(admin, "USER_DELETION_REQUESTED", "USER", id, req.reason(), null);
        return detail(admin, id);
    }

    @PostMapping("/{id}/sessions/revoke")
    @Transactional
    public Map<String, Object> revokeSessions(@AuthenticationPrincipal AppUserPrincipal admin, @PathVariable long id) {
        int n = sessions.invalidateAll(id);
        audit.admin(admin, "USER_SESSIONS_REVOKED", "USER", id, null, "sessions=" + n);
        return Map.of("revoked", n);
    }
}
