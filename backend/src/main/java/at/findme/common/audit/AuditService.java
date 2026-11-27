package at.findme.common.audit;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.security.AppUserPrincipal;

/** Protokollierung administrativer Tätigkeiten (ADM09) und sicherheitsrelevanter Ereignisse (SEC10). */
@Service
public class AuditService {

    private final JdbcTemplate jdbc;

    public AuditService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Administrativer Vorgang. Läuft in der Transaktion des Aufrufers – scheitert der Vorgang, entfällt auch der Eintrag. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void admin(AppUserPrincipal actor, String action, String targetType, Object targetId, String reason, String details) {
        jdbc.update("insert into audit_logs (actor_user_id, actor_email, action, target_type, target_id, reason, details) "
                        + "values (?, ?, ?, ?, ?, ?, ?)",
                actor == null ? null : actor.getId(), actor == null ? null : actor.getEmail(), action, targetType,
                targetId == null ? null : String.valueOf(targetId), truncate(reason, 1000), details);
    }

    /**
     * Sicherheitsereignis. Läuft in der Transaktion des Aufrufers (Fremdschlüssel auf gerade
     * angelegte Benutzer); Aufrufer mit Fehlversuchen verwenden {@code noRollbackFor}, damit
     * der Eintrag trotz Fehlerantwort erhalten bleibt.
     */
    @Transactional
    public void security(Long userId, String eventType, String ipHash, String details) {
        jdbc.update("insert into security_events (user_id, event_type, ip_hash, details) values (?, ?, ?, ?)",
                userId, eventType, ipHash, truncate(details, 1000));
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
