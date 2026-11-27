package at.findme.user;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.audit.AuditService;
import at.findme.common.config.AppProperties;
import at.findme.common.error.ApiException;
import at.findme.common.security.AppUserPrincipal;
import at.findme.common.security.SessionService;
import at.findme.common.settings.SettingsService;
import at.findme.notification.MailService;
import at.findme.notification.NotificationService;
import at.findme.plan.PlanService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/** Registrierung, Anmeldung (inkl. 2FA), E-Mail-Bestätigung und Passwort-Reset (Modul A). */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final Duration VERIFY_VALIDITY = Duration.ofHours(48);
    private static final Duration RESET_VALIDITY = Duration.ofHours(1);
    private static final long MFA_PENDING_SECONDS = 300;

    /** Ergebnis eines Anmeldeversuchs. */
    public record LoginResult(boolean mfaRequired, AppUserPrincipal principal) {
    }

    private final UserRepository users;
    private final RoleRepository roles;
    private final UserProfileRepository profiles;
    private final PasswordEncoder encoder;
    private final AuthTokenService tokens;
    private final MailService mail;
    private final NotificationService notifications;
    private final SessionService sessions;
    private final SettingsService settings;
    private final PlanService plans;
    private final AuditService audit;
    private final TwoFactorService twoFactor;
    private final AppProperties props;
    private volatile String dummyHash;

    public AuthService(UserRepository users, RoleRepository roles, UserProfileRepository profiles,
                       PasswordEncoder encoder, AuthTokenService tokens, MailService mail,
                       NotificationService notifications, SessionService sessions, SettingsService settings,
                       PlanService plans, AuditService audit, TwoFactorService twoFactor, AppProperties props) {
        this.users = users;
        this.roles = roles;
        this.profiles = profiles;
        this.encoder = encoder;
        this.tokens = tokens;
        this.mail = mail;
        this.notifications = notifications;
        this.sessions = sessions;
        this.settings = settings;
        this.plans = plans;
        this.audit = audit;
        this.twoFactor = twoFactor;
        this.props = props;
    }

    /**
     * Registrierung. Zum Schutz vor Konten-Ermittlung (Enumeration) ist die Antwort immer gleich –
     * bei bereits existierender Adresse wird nur ggf. die Bestätigung erneut versendet.
     */
    @Transactional
    public void register(String rawEmail, String password, String language) {
        if (!settings.getBool("system.registrationOpen", true)) {
            throw ApiException.forbidden("REGISTRATION_CLOSED", "Registrierungen sind derzeit nicht möglich");
        }
        String email = PasswordPolicy.normalizeEmail(rawEmail);
        PasswordPolicy.check(password, email);
        String lang = settings.normalizeLanguage(language);
        Optional<User> existing = users.findByEmail(email);
        if (existing.isPresent()) {
            User u = existing.get();
            if (u.getStatus() == UserStatus.PENDING_VERIFICATION) {
                sendVerification(u, lang);
            }
            return;
        }
        User user = createUser(email, password, UserStatus.PENDING_VERIFICATION, Role.USER);
        profiles.save(new UserProfile(user.getId(), lang));
        plans.assignDefault(user.getId());
        audit.security(user.getId(), "REGISTERED", null, null);
        sendVerification(user, lang);
    }

    /** Legt einen Benutzer an (auch für Demo- und Bootstrap-Konten). */
    @Transactional
    public User createUser(String email, String password, UserStatus status, String... roleNames) {
        User user = new User();
        user.setEmail(PasswordPolicy.normalizeEmail(email));
        user.setPasswordHash(encoder.encode(password));
        user.setStatus(status);
        if (status == UserStatus.ACTIVE) {
            user.setEmailVerifiedAt(Instant.now());
        }
        for (String r : roleNames) {
            user.getRoles().add(roles.findByName(r).orElseThrow(() -> new IllegalStateException("Rolle fehlt: " + r)));
        }
        return users.saveAndFlush(user);
    }

    void sendVerification(User user, String lang) {
        String token = tokens.create(user.getId(), AuthTokenService.Purpose.EMAIL_VERIFICATION, VERIFY_VALIDITY);
        mail.sendTemplate(user.getEmail(), "VERIFY_EMAIL", lang, Map.of(
                "link", props.baseUrl() + "/verify-email?token=" + token,
                "hours", String.valueOf(VERIFY_VALIDITY.toHours())));
    }

    @Transactional
    public void resendVerification(String rawEmail) {
        users.findByEmail(PasswordPolicy.normalizeEmail(rawEmail))
                .filter(u -> u.getEmailVerifiedAt() == null)
                .filter(u -> u.getStatus() == UserStatus.PENDING_VERIFICATION || u.getStatus() == UserStatus.ACTIVE)
                .ifPresent(u -> sendVerification(u, language(u.getId())));
    }

    @Transactional
    public void verifyEmail(String token) {
        long userId = tokens.consume(token, AuthTokenService.Purpose.EMAIL_VERIFICATION)
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "Der Link ist ungültig oder abgelaufen"));
        User user = users.findById(userId).orElseThrow(ApiException::notFound);
        user.setEmailVerifiedAt(Instant.now());
        if (user.getStatus() == UserStatus.PENDING_VERIFICATION) {
            user.setStatus(UserStatus.ACTIVE);
        }
        audit.security(userId, "EMAIL_VERIFIED", null, null);
    }

    /** Erster Anmeldeschritt (E-Mail + Passwort). */
    @Transactional(noRollbackFor = ApiException.class)
    public LoginResult login(String rawEmail, String password, String ipHash, HttpServletRequest request,
                             HttpServletResponse response) {
        String email = PasswordPolicy.normalizeEmail(rawEmail);
        Optional<User> found = email == null ? Optional.empty() : users.findByEmail(email);
        if (found.isEmpty()) {
            // gleiche Rechenzeit wie bei existierendem Konto
            encoder.matches(password == null ? "" : password, dummyHash());
            audit.security(null, "LOGIN_FAILED_UNKNOWN", ipHash, null);
            throw invalidCredentials();
        }
        User user = found.get();
        Instant now = Instant.now();
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            audit.security(user.getId(), "LOGIN_WHILE_LOCKED", ipHash, null);
            throw new ApiException(org.springframework.http.HttpStatus.LOCKED, "ACCOUNT_LOCKED",
                    "Zu viele Fehlversuche. Das Konto ist vorübergehend gesperrt.");
        }
        if (!encoder.matches(password == null ? "" : password, user.getPasswordHash())) {
            registerFailure(user, ipHash);
            throw invalidCredentials();
        }
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        checkStatus(user);
        if (user.isTotpEnabled()) {
            HttpSession session = request.getSession(true);
            session.setAttribute(SessionService.PENDING_MFA_USER, user.getId());
            session.setAttribute(SessionService.PENDING_MFA_SINCE, now.getEpochSecond());
            return new LoginResult(true, null);
        }
        AppUserPrincipal principal = completeLogin(user, false, ipHash, request, response);
        return new LoginResult(false, principal);
    }

    /** Zweiter Anmeldeschritt (TOTP oder Wiederherstellungscode). */
    @Transactional(noRollbackFor = ApiException.class)
    public AppUserPrincipal loginSecondFactor(String code, String ipHash, HttpServletRequest request,
                                              HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        Object uid = session == null ? null : session.getAttribute(SessionService.PENDING_MFA_USER);
        Object since = session == null ? null : session.getAttribute(SessionService.PENDING_MFA_SINCE);
        if (!(uid instanceof Long userId) || !(since instanceof Long started)
                || Instant.now().getEpochSecond() - started > MFA_PENDING_SECONDS) {
            throw ApiException.unauthorized("MFA_SESSION_EXPIRED", "Bitte melde dich erneut an");
        }
        User user = users.findById(userId).orElseThrow(() -> ApiException.unauthorized("MFA_SESSION_EXPIRED", "Bitte melde dich erneut an"));
        if (!twoFactor.verify(user, code)) {
            registerFailure(user, ipHash);
            throw ApiException.unauthorized("INVALID_CODE", "Der Code ist ungültig");
        }
        checkStatus(user);
        user.setFailedLoginCount(0);
        return completeLogin(user, true, ipHash, request, response);
    }

    private AppUserPrincipal completeLogin(User user, boolean mfa, String ipHash, HttpServletRequest request,
                                           HttpServletResponse response) {
        user.setLastLoginAt(Instant.now());
        AppUserPrincipal principal = principalOf(user, mfa);
        sessions.establish(principal, request, response);
        audit.security(user.getId(), mfa ? "LOGIN_SUCCESS_MFA" : "LOGIN_SUCCESS", ipHash, null);
        return principal;
    }

    public AppUserPrincipal principalOf(User user, boolean mfa) {
        return new AppUserPrincipal(user.getId(), user.getEmail(), user.roleNames(), mfa && user.isTotpEnabled(),
                language(user.getId()));
    }

    private void checkStatus(User user) {
        switch (user.getStatus()) {
            case ACTIVE -> {
            }
            case PENDING_VERIFICATION -> throw ApiException.forbidden("EMAIL_NOT_VERIFIED",
                    "Bitte bestätige zuerst deine E-Mail-Adresse");
            case BLOCKED -> throw ApiException.forbidden("ACCOUNT_BLOCKED", "Dieses Konto wurde gesperrt");
            case DEACTIVATED -> throw ApiException.forbidden("ACCOUNT_DEACTIVATED", "Dieses Konto ist deaktiviert");
            case DELETION_REQUESTED -> throw ApiException.forbidden("ACCOUNT_DELETED", "Dieses Konto wird gelöscht");
            default -> throw invalidCredentials();
        }
    }

    private void registerFailure(User user, String ipHash) {
        int max = settings.getInt("security.loginMaxAttempts", 5);
        int failures = user.getFailedLoginCount() + 1;
        audit.security(user.getId(), "LOGIN_FAILED", ipHash, "Fehlversuch " + failures);
        if (failures >= max) {
            user.setFailedLoginCount(0);
            user.setLockedUntil(Instant.now().plus(Duration.ofMinutes(settings.getInt("security.loginLockMinutes", 15))));
            audit.security(user.getId(), "ACCOUNT_TEMP_LOCKED", ipHash, null);
            notifications.securityAlert(user.getId(),
                    "Dein Konto wurde nach mehreren fehlgeschlagenen Anmeldeversuchen vorübergehend gesperrt.",
                    "Your account was temporarily locked after several failed sign-in attempts.");
        } else {
            user.setFailedLoginCount(failures);
        }
        users.save(user);
    }

    private static ApiException invalidCredentials() {
        return ApiException.unauthorized("INVALID_CREDENTIALS", "E-Mail-Adresse oder Passwort ist falsch");
    }

    private String dummyHash() {
        if (dummyHash == null) {
            dummyHash = encoder.encode("findme-dummy-password-for-timing");
        }
        return dummyHash;
    }

    @Transactional
    public void forgotPassword(String rawEmail) {
        users.findByEmail(PasswordPolicy.normalizeEmail(rawEmail))
                .filter(u -> u.getStatus() == UserStatus.ACTIVE || u.getStatus() == UserStatus.PENDING_VERIFICATION)
                .ifPresent(u -> {
                    String token = tokens.create(u.getId(), AuthTokenService.Purpose.PASSWORD_RESET, RESET_VALIDITY);
                    mail.sendTemplate(u.getEmail(), "PASSWORD_RESET", language(u.getId()), Map.of(
                            "link", props.baseUrl() + "/reset-password?token=" + token,
                            "hours", String.valueOf(RESET_VALIDITY.toHours())));
                    audit.security(u.getId(), "PASSWORD_RESET_REQUESTED", null, null);
                });
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        long userId = tokens.consume(token, AuthTokenService.Purpose.PASSWORD_RESET)
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "Der Link ist ungültig oder abgelaufen"));
        User user = users.findById(userId).orElseThrow(ApiException::notFound);
        PasswordPolicy.check(newPassword, user.getEmail());
        user.setPasswordHash(encoder.encode(newPassword));
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        if (user.getStatus() == UserStatus.PENDING_VERIFICATION) {
            // Wer den Link aus dem Postfach nutzt, hat die Adresse bestätigt.
            user.setEmailVerifiedAt(Instant.now());
            user.setStatus(UserStatus.ACTIVE);
        }
        int ended = sessions.invalidateAll(userId);
        log.info("Passwort zurückgesetzt für Benutzer {}, {} Sitzung(en) beendet", userId, ended);
        audit.security(userId, "PASSWORD_RESET", null, null);
        notifications.securityAlert(userId, "Dein Passwort wurde zurückgesetzt.", "Your password was reset.");
    }

    private String language(long userId) {
        return profiles.findById(userId).map(UserProfile::getPreferredLanguage).orElse("de");
    }
}
