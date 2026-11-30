package at.findme.user;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import at.findme.common.audit.AuditService;
import at.findme.common.error.ApiException;
import at.findme.common.security.AppUserPrincipal;
import at.findme.common.security.SessionService;
import at.findme.common.settings.SettingsService;
import at.findme.notification.NotificationService;
import at.findme.plan.Plan;
import at.findme.plan.PlanService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/users/me")
@Tag(name = "Benutzerprofil")
public class UserController {

    public record ProfileDto(Long id, String email, boolean emailVerified, String status, String firstName,
                             String lastName, String phone, String contactEmail, String preferredLanguage,
                             boolean notifyEmailNewConversation, boolean notifyEmailNewMessage,
                             boolean notifyEmailItemReturned, boolean notifyEmailContactShared,
                             boolean notifyEmailSystem, boolean totpEnabled, int recoveryCodesLeft,
                             String plan, int maxItems, int maxQrPerItem, List<String> roles, Instant createdAt) {
    }

    public record ProfileUpdate(@Size(max = 100) String firstName, @Size(max = 100) String lastName,
                                @Size(max = 40) @Pattern(regexp = "^$|^[+0-9 ()/\\-]{3,40}$", message = "Ungültige Telefonnummer") String phone,
                                @Size(max = 320) @Pattern(regexp = "^$|^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", message = "Ungültige E-Mail-Adresse") String contactEmail,
                                @Size(max = 5) String preferredLanguage,
                                Boolean notifyEmailNewConversation, Boolean notifyEmailNewMessage,
                                Boolean notifyEmailItemReturned, Boolean notifyEmailContactShared,
                                Boolean notifyEmailSystem) {
    }

    public record PasswordChange(@NotBlank String currentPassword, @NotBlank @Size(max = 200) String newPassword) {
    }

    public record EmailChange(@NotBlank @Email @Size(max = 320) String newEmail, @NotBlank String password) {
    }

    public record PasswordConfirm(@NotBlank String password) {
    }

    public record CodeConfirm(@NotBlank @Size(max = 20) String code) {
    }

    public record DisableTwoFactor(@NotBlank String password, @Size(max = 20) String code) {
    }

    private final UserRepository users;
    private final UserProfileRepository profiles;
    private final PasswordEncoder encoder;
    private final PlanService plans;
    private final TwoFactorService twoFactor;
    private final AccountService accounts;
    private final DataExportService exports;
    private final SessionService sessions;
    private final SettingsService settings;
    private final AuthService auth;
    private final NotificationService notifications;
    private final AuditService audit;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public UserController(UserRepository users, UserProfileRepository profiles, PasswordEncoder encoder,
                          PlanService plans, TwoFactorService twoFactor, AccountService accounts,
                          DataExportService exports, SessionService sessions, SettingsService settings,
                          AuthService auth, NotificationService notifications,
                          AuditService audit, JdbcTemplate jdbc, ObjectMapper mapper) {
        this.users = users;
        this.profiles = profiles;
        this.encoder = encoder;
        this.plans = plans;
        this.twoFactor = twoFactor;
        this.accounts = accounts;
        this.exports = exports;
        this.sessions = sessions;
        this.settings = settings;
        this.auth = auth;
        this.notifications = notifications;
        this.audit = audit;
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    private User load(AppUserPrincipal p) {
        return users.findById(p.getId()).orElseThrow(() -> ApiException.unauthorized("UNAUTHENTICATED", "Anmeldung erforderlich"));
    }

    private UserProfile profile(long userId) {
        return profiles.findById(userId).orElseGet(() -> profiles.save(new UserProfile(userId, "de")));
    }

    @GetMapping
    @Transactional
    public ProfileDto me(@AuthenticationPrincipal AppUserPrincipal p) {
        User u = load(p);
        UserProfile pr = profile(u.getId());
        return new ProfileDto(u.getId(), u.getEmail(), u.getEmailVerifiedAt() != null, u.getStatus().name(),
                pr.getFirstName(), pr.getLastName(), pr.getPhone(), pr.getContactEmail(), pr.getPreferredLanguage(),
                pr.isNotifyEmailNewConversation(), pr.isNotifyEmailNewMessage(), pr.isNotifyEmailItemReturned(),
                pr.isNotifyEmailContactShared(), pr.isNotifyEmailSystem(), u.isTotpEnabled(),
                u.isTotpEnabled() ? twoFactor.remainingRecoveryCodes(u.getId()) : 0,
                plans.currentPlan(u.getId()).map(Plan::getCode).orElse(PlanService.DEFAULT_PLAN),
                plans.maxItems(u), plans.maxQrPerItem(u.getId()), List.copyOf(u.roleNames()), u.getCreatedAt());
    }

    @PatchMapping
    @Transactional
    public ProfileDto update(@AuthenticationPrincipal AppUserPrincipal p, @Valid @RequestBody ProfileUpdate req) {
        UserProfile pr = profile(p.getId());
        if (req.firstName() != null) pr.setFirstName(blankToNull(req.firstName()));
        if (req.lastName() != null) pr.setLastName(blankToNull(req.lastName()));
        if (req.phone() != null) pr.setPhone(blankToNull(req.phone()));
        if (req.contactEmail() != null) pr.setContactEmail(blankToNull(req.contactEmail()));
        if (req.preferredLanguage() != null) pr.setPreferredLanguage(settings.normalizeLanguage(req.preferredLanguage()));
        if (req.notifyEmailNewConversation() != null) pr.setNotifyEmailNewConversation(req.notifyEmailNewConversation());
        if (req.notifyEmailNewMessage() != null) pr.setNotifyEmailNewMessage(req.notifyEmailNewMessage());
        if (req.notifyEmailItemReturned() != null) pr.setNotifyEmailItemReturned(req.notifyEmailItemReturned());
        if (req.notifyEmailContactShared() != null) pr.setNotifyEmailContactShared(req.notifyEmailContactShared());
        if (req.notifyEmailSystem() != null) pr.setNotifyEmailSystem(req.notifyEmailSystem());
        profiles.save(pr);
        return me(p);
    }

    @PostMapping("/password")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal AppUserPrincipal p, @Valid @RequestBody PasswordChange req,
                               HttpServletRequest request) {
        User u = load(p);
        if (!encoder.matches(req.currentPassword(), u.getPasswordHash())) {
            throw ApiException.badRequest("INVALID_PASSWORD", "Das aktuelle Passwort ist falsch");
        }
        PasswordPolicy.check(req.newPassword(), u.getEmail());
        u.setPasswordHash(encoder.encode(req.newPassword()));
        sessions.invalidateOthers(u.getId(), request);
        audit.security(u.getId(), "PASSWORD_CHANGED", null, null);
        notifications.securityAlert(u.getId(), "Dein Passwort wurde geändert.", "Your password was changed.");
    }

    /** Ändert die Anmelde-E-Mail; die neue Adresse muss bestätigt werden. */
    @PostMapping("/email")
    @Transactional
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void changeEmail(@AuthenticationPrincipal AppUserPrincipal p, @Valid @RequestBody EmailChange req,
                            HttpServletRequest request) {
        User u = load(p);
        if (!encoder.matches(req.password(), u.getPasswordHash())) {
            throw ApiException.badRequest("INVALID_PASSWORD", "Das Passwort ist falsch");
        }
        String email = PasswordPolicy.normalizeEmail(req.newEmail());
        if (users.emailExists(email)) {
            throw ApiException.conflict("EMAIL_IN_USE", "Diese E-Mail-Adresse kann nicht verwendet werden");
        }
        String old = u.getEmail();
        u.setEmail(email);
        u.setEmailVerifiedAt(null);
        users.saveAndFlush(u);
        auth.sendVerification(u, profile(u.getId()).getPreferredLanguage());
        audit.security(u.getId(), "EMAIL_CHANGED", null, null);
        notifications.securityAlert(u.getId(), "Die Anmelde-E-Mail-Adresse wurde geändert (bisher " + old + ").",
                "The sign-in email address was changed (previously " + old + ").");
        sessions.invalidateAll(u.getId());
        sessions.logout(request);
    }

    @PostMapping("/2fa/setup")
    public TwoFactorService.SetupResponse setupTwoFactor(@AuthenticationPrincipal AppUserPrincipal p) {
        return twoFactor.setup(p.getId());
    }

    @PostMapping("/2fa/enable")
    public Map<String, Object> enableTwoFactor(@AuthenticationPrincipal AppUserPrincipal p,
                                               @Valid @RequestBody CodeConfirm req) {
        List<String> codes = twoFactor.enable(p.getId(), req.code());
        return Map.of("recoveryCodes", codes, "reloginRequired", p.hasPrivilegedRole());
    }

    @PostMapping("/2fa/disable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disableTwoFactor(@AuthenticationPrincipal AppUserPrincipal p, @Valid @RequestBody DisableTwoFactor req,
                                 HttpServletRequest request) {
        twoFactor.disable(p.getId(), req.password(), req.code());
        if (p.hasPrivilegedRole()) {
            sessions.logout(request);
        }
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal AppUserPrincipal p) throws Exception {
        Map<String, Object> data = exports.export(p.getId());
        byte[] json = mapper.copy().enable(SerializationFeature.INDENT_OUTPUT).writeValueAsBytes(data);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"findme-datenexport.json\"")
                .contentType(MediaType.APPLICATION_JSON)
                .body(json);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> delete(@AuthenticationPrincipal AppUserPrincipal p, @Valid @RequestBody PasswordConfirm req,
                                      HttpServletRequest request) {
        User u = load(p);
        if (!encoder.matches(req.password(), u.getPasswordHash())) {
            throw ApiException.badRequest("INVALID_PASSWORD", "Das Passwort ist falsch");
        }
        accounts.requestDeletion(u.getId(), "Benutzer");
        sessions.logout(request);
        int days = settings.getInt("retention.deletedAccountDays", 14);
        return Map.of("status", "DELETION_REQUESTED", "purgeAfter", Instant.now().plus(Duration.ofDays(days)).toString());
    }

    /** Eigene Statistiken (Kap. 4: „Systemstatistiken einsehen – Eigene“). */
    @GetMapping("/stats")
    public Map<String, Object> stats(@AuthenticationPrincipal AppUserPrincipal p) {
        long id = p.getId();
        return Map.of(
                "items", count("select count(*) from items where owner_id = ? and deleted_at is null", id),
                "scansTotal", count("select coalesce(sum(q.scan_count), 0) from qr_codes q join items i on i.id = q.item_id where i.owner_id = ?", id),
                "scansLast30Days", count("select count(*) from scan_events s join qr_codes q on q.id = s.qr_code_id join items i on i.id = q.item_id "
                        + "where i.owner_id = ? and s.scanned_at > now() - interval '30 days'", id),
                "conversations", count("select count(*) from conversations where owner_id = ?", id),
                "openConversations", count("select count(*) from conversations where owner_id = ? and status = 'OPEN'", id),
                "returned", count("select count(*) from items where owner_id = ? and lost_status = 'RETURNED' and deleted_at is null", id),
                "perItem", jdbc.queryForList("select i.id, i.name, coalesce(sum(q.scan_count), 0) as scans, "
                        + "(select count(*) from conversations c where c.item_id = i.id) as conversations "
                        + "from items i left join qr_codes q on q.item_id = i.id where i.owner_id = ? and i.deleted_at is null "
                        + "group by i.id, i.name order by i.name", id));
    }

    private long count(String sql, long id) {
        Long n = jdbc.queryForObject(sql, Long.class, id);
        return n == null ? 0 : n;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
