package at.findme.user;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.audit.AuditService;
import at.findme.common.crypto.Base32;
import at.findme.common.crypto.SecretCipher;
import at.findme.common.crypto.Tokens;
import at.findme.common.crypto.Totp;
import at.findme.common.error.ApiException;
import at.findme.notification.NotificationService;
import at.findme.qr.QrImageService;

/** Zwei-Faktor-Authentifizierung mit TOTP und Wiederherstellungscodes (A10, SEC07). */
@Service
public class TwoFactorService {

    public record SetupResponse(String secret, String otpauthUri, String qrDataUrl) {
    }

    private final UserRepository users;
    private final SecretCipher cipher;
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final QrImageService qrImages;
    private final NotificationService notifications;
    private final AuditService audit;
    /** Zuletzt akzeptierter Zeitschritt je Benutzer – verhindert die Wiederverwendung eines Codes. */
    private final Map<Long, Long> lastCounter = new ConcurrentHashMap<>();

    public TwoFactorService(UserRepository users, SecretCipher cipher, JdbcTemplate jdbc, PasswordEncoder encoder,
                            QrImageService qrImages, NotificationService notifications, AuditService audit) {
        this.users = users;
        this.cipher = cipher;
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.qrImages = qrImages;
        this.notifications = notifications;
        this.audit = audit;
    }

    @Transactional
    public SetupResponse setup(long userId) {
        User user = users.findById(userId).orElseThrow(ApiException::notFound);
        if (user.isTotpEnabled()) {
            throw ApiException.conflict("TOTP_ALREADY_ENABLED", "Zwei-Faktor-Authentifizierung ist bereits aktiv");
        }
        byte[] secret = Totp.newSecret();
        user.setTotpSecretEnc(cipher.encrypt(secret));
        String b32 = Base32.encode(secret);
        String uri = Totp.otpauthUri("FindMe & ContactMe", user.getEmail(), b32);
        return new SetupResponse(b32, uri, qrImages.pngDataUrl(uri, 240));
    }

    /** Aktiviert 2FA nach Bestätigung eines Codes und liefert einmalig die Wiederherstellungscodes. */
    @Transactional
    public List<String> enable(long userId, String code) {
        User user = users.findById(userId).orElseThrow(ApiException::notFound);
        if (user.isTotpEnabled()) {
            throw ApiException.conflict("TOTP_ALREADY_ENABLED", "Zwei-Faktor-Authentifizierung ist bereits aktiv");
        }
        if (user.getTotpSecretEnc() == null || !verifyTotp(user, code)) {
            throw ApiException.badRequest("INVALID_CODE", "Der Code ist ungültig");
        }
        user.setTotpEnabled(true);
        jdbc.update("delete from user_recovery_codes where user_id = ?", userId);
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String c = Tokens.randomBase62(8).substring(0, 10).toLowerCase();
            codes.add(c.substring(0, 5) + "-" + c.substring(5));
            jdbc.update("insert into user_recovery_codes (user_id, code_hash) values (?, ?)", userId,
                    Tokens.sha256Hex(c));
        }
        audit.security(userId, "TOTP_ENABLED", null, null);
        notifications.securityAlert(userId, "Zwei-Faktor-Authentifizierung wurde aktiviert.",
                "Two-factor authentication was enabled.");
        return codes;
    }

    @Transactional
    public void disable(long userId, String password, String code) {
        User user = users.findById(userId).orElseThrow(ApiException::notFound);
        if (!encoder.matches(password == null ? "" : password, user.getPasswordHash())) {
            throw ApiException.badRequest("INVALID_PASSWORD", "Das Passwort ist falsch");
        }
        if (user.isTotpEnabled() && !verify(user, code)) {
            throw ApiException.badRequest("INVALID_CODE", "Der Code ist ungültig");
        }
        user.setTotpEnabled(false);
        user.setTotpSecretEnc(null);
        jdbc.update("delete from user_recovery_codes where user_id = ?", userId);
        audit.security(userId, "TOTP_DISABLED", null, null);
        notifications.securityAlert(userId, "Zwei-Faktor-Authentifizierung wurde deaktiviert.",
                "Two-factor authentication was disabled.");
    }

    /** Prüft einen TOTP-Code oder einen Wiederherstellungscode. */
    @Transactional
    public boolean verify(User user, String code) {
        if (code == null) {
            return false;
        }
        String c = code.trim();
        if (c.replace(" ", "").length() == Totp.DIGITS) {
            return verifyTotp(user, c);
        }
        String normalized = c.replace("-", "").replace(" ", "").toLowerCase();
        int used = jdbc.update("update user_recovery_codes set used_at = now() where user_id = ? and code_hash = ? and used_at is null",
                user.getId(), Tokens.sha256Hex(normalized));
        if (used > 0) {
            audit.security(user.getId(), "RECOVERY_CODE_USED", null, null);
            return true;
        }
        return false;
    }

    private boolean verifyTotp(User user, String code) {
        if (user.getTotpSecretEnc() == null) {
            return false;
        }
        byte[] secret = cipher.decrypt(user.getTotpSecretEnc());
        long counter = Totp.verify(secret, code, System.currentTimeMillis() / 1000, 1);
        if (counter < 0) {
            return false;
        }
        Long previous = lastCounter.get(user.getId());
        if (previous != null && counter <= previous) {
            return false;
        }
        lastCounter.put(user.getId(), counter);
        return true;
    }

    public int remainingRecoveryCodes(long userId) {
        Integer n = jdbc.queryForObject("select count(*) from user_recovery_codes where user_id = ? and used_at is null",
                Integer.class, userId);
        return n == null ? 0 : n;
    }
}
