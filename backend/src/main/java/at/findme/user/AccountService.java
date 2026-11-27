package at.findme.user;

import java.time.Instant;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.audit.AuditService;
import at.findme.common.error.ApiException;
import at.findme.common.security.SessionService;

/**
 * Statuswechsel von Konten (Löschung A08, Sperrung ADM04, Deaktivierung ADM03).
 * Die endgültige Bereinigung gelöschter Konten erfolgt durch den Aufbewahrungsjob.
 */
@Service
public class AccountService {

    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final SessionService sessions;
    private final AuditService audit;

    public AccountService(UserRepository users, JdbcTemplate jdbc, SessionService sessions, AuditService audit) {
        this.users = users;
        this.jdbc = jdbc;
        this.sessions = sessions;
        this.audit = audit;
    }

    /** Löst die Kontolöschung aus: Codes werden sofort deaktiviert, Konversationen geschlossen. */
    @Transactional
    public void requestDeletion(long userId, String initiatedBy) {
        User user = users.findById(userId).orElseThrow(ApiException::notFound);
        if (user.getStatus() == UserStatus.DELETION_REQUESTED) {
            return;
        }
        user.setStatus(UserStatus.DELETION_REQUESTED);
        user.setDeletionRequestedAt(Instant.now());
        disablePublicPresence(userId, "ACCOUNT_DELETED",
                "Der Eigentümer hat sein Konto gelöscht. Die Konversation wurde beendet.");
        sessions.invalidateAll(userId);
        audit.security(userId, "DELETION_REQUESTED", null, "durch " + initiatedBy);
    }

    @Transactional
    public void block(long userId, String reason) {
        User user = users.findById(userId).orElseThrow(ApiException::notFound);
        user.setStatus(UserStatus.BLOCKED);
        user.setBlockedReason(reason);
        disablePublicPresence(userId, "OWNER_BLOCKED", "Diese Konversation wurde von FindMe beendet.");
        sessions.invalidateAll(userId);
        audit.security(userId, "ACCOUNT_BLOCKED", null, reason);
    }

    @Transactional
    public void deactivate(long userId, String reason) {
        User user = users.findById(userId).orElseThrow(ApiException::notFound);
        user.setStatus(UserStatus.DEACTIVATED);
        user.setBlockedReason(reason);
        sessions.invalidateAll(userId);
        audit.security(userId, "ACCOUNT_DEACTIVATED", null, reason);
    }

    /** Reaktiviert ein gesperrtes oder deaktiviertes Konto. Deaktivierte QR-Codes bleiben deaktiviert. */
    @Transactional
    public void activate(long userId) {
        User user = users.findById(userId).orElseThrow(ApiException::notFound);
        if (user.getStatus() == UserStatus.DELETION_REQUESTED) {
            user.setDeletionRequestedAt(null);
        }
        user.setStatus(user.getEmailVerifiedAt() == null ? UserStatus.PENDING_VERIFICATION : UserStatus.ACTIVE);
        user.setBlockedReason(null);
        user.setLockedUntil(null);
        user.setFailedLoginCount(0);
        audit.security(userId, "ACCOUNT_ACTIVATED", null, null);
    }

    private void disablePublicPresence(long userId, String reason, String systemMessage) {
        jdbc.update("update qr_codes set status = 'DEACTIVATED', deactivated_at = now(), deactivated_reason = ? "
                + "where status = 'ACTIVE' and item_id in (select id from items where owner_id = ?)", reason, userId);
        jdbc.update("insert into messages (conversation_id, sender, body) select id, 'SYSTEM', ? from conversations "
                + "where owner_id = ? and status = 'OPEN'", systemMessage, userId);
        jdbc.update("update conversations set status = 'CLOSED', closed_by = 'SYSTEM', closed_at = now() "
                + "where owner_id = ? and status = 'OPEN'", userId);
    }
}
