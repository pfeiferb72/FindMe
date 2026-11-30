package at.findme.user;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.crypto.Tokens;

/** Einmal-Token für E-Mail-Bestätigung und Passwort-Reset. Gespeichert wird nur der SHA-256-Hash. */
@Service
public class AuthTokenService {

    public enum Purpose { EMAIL_VERIFICATION, PASSWORD_RESET }

    private final JdbcTemplate jdbc;

    public AuthTokenService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public String create(long userId, Purpose purpose, Duration validity) {
        // ältere, unbenutzte Token desselben Zwecks werden ungültig
        jdbc.update("update auth_tokens set used_at = now() where user_id = ? and purpose = ? and used_at is null",
                userId, purpose.name());
        String raw = Tokens.secretToken();
        jdbc.update("insert into auth_tokens (user_id, purpose, token_hash, expires_at) values (?, ?, ?, ?)",
                userId, purpose.name(), Tokens.sha256Hex(raw), Timestamp.from(Instant.now().plus(validity)));
        return raw;
    }

    /** Löst ein Token ein und liefert die Benutzer-ID, wenn es gültig und unbenutzt war. */
    @Transactional
    public Optional<Long> consume(String raw, Purpose purpose) {
        if (!Tokens.isWellFormed(raw, 20, 64)) {
            return Optional.empty();
        }
        List<Long> ids = jdbc.queryForList(
                "update auth_tokens set used_at = now() where token_hash = ? and purpose = ? and used_at is null "
                        + "and expires_at > now() returning user_id",
                Long.class, Tokens.sha256Hex(raw), purpose.name());
        return ids.stream().findFirst();
    }
}
