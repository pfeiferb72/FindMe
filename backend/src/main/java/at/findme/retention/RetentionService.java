package at.findme.retention;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import at.findme.common.settings.SettingsService;
import at.findme.storage.AttachmentService;

/**
 * Dokumentierte Löschstrategie (Kap. 11.2). Fristen stammen aus der Systemkonfiguration und
 * können ohne Codeänderung angepasst werden. Bilder werden nach erfolgreicher Transaktion
 * auch aus dem Object Storage entfernt.
 */
@Service
public class RetentionService {

    private static final Logger log = LoggerFactory.getLogger(RetentionService.class);

    private static final String EXPIRED_CONVERSATIONS =
            "select id from conversations where (status = 'OPEN' and last_activity_at < now() - make_interval(days => ?)) "
                    + "or (status = 'CLOSED' and coalesce(closed_at, last_activity_at) < now() - make_interval(days => ?))";

    private static final String PURGEABLE_USERS =
            "select id from users where status = 'DELETION_REQUESTED' and deletion_requested_at < now() - make_interval(days => ?)";

    private final JdbcTemplate jdbc;
    private final SettingsService settings;
    private final AttachmentService attachments;
    private final TransactionTemplate tx;

    public RetentionService(JdbcTemplate jdbc, SettingsService settings, AttachmentService attachments,
                            PlatformTransactionManager txManager) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.attachments = attachments;
        this.tx = new TransactionTemplate(txManager);
    }

    public Map<String, Integer> run() {
        List<String> objectKeys = new ArrayList<>();
        Map<String, Integer> result = tx.execute(status -> purgeDatabase(objectKeys));
        for (String key : objectKeys) {
            attachments.deleteQuietly(key);
        }
        Map<String, Integer> out = new LinkedHashMap<>(result == null ? Map.of() : result);
        out.put("storageObjects", objectKeys.size());
        log.info("Aufbewahrungslauf abgeschlossen: {}", out);
        return out;
    }

    private Map<String, Integer> purgeDatabase(List<String> objectKeys) {
        Map<String, Integer> r = new LinkedHashMap<>();
        int open = settings.getInt("retention.openConversationDays", 180);
        int closed = settings.getInt("retention.closedConversationDays", 90);
        int logs = settings.getInt("retention.technicalLogDays", 30);
        int unverified = settings.getInt("retention.unverifiedAccountDays", 30);
        int deleted = Math.min(30, settings.getInt("retention.deletedAccountDays", 14));

        // Konversationen nach Frist
        objectKeys.addAll(jdbc.queryForList("select storage_key from attachments where conversation_id in ("
                + EXPIRED_CONVERSATIONS + ")", String.class, open, closed));
        jdbc.update("update abuse_reports set conversation_id = null, message_id = null where conversation_id in ("
                + EXPIRED_CONVERSATIONS + ")", open, closed);
        r.put("conversations", jdbc.update("delete from conversations where id in (" + EXPIRED_CONVERSATIONS + ")", open, closed));

        // Technische Protokolle und abgelaufene Token
        r.put("scanEvents", jdbc.update("delete from scan_events where scanned_at < now() - make_interval(days => ?)", logs));
        r.put("securityEvents", jdbc.update("delete from security_events where created_at < now() - make_interval(days => ?)", logs));
        r.put("authTokens", jdbc.update("delete from auth_tokens where expires_at < now() - interval '1 day'"));
        r.put("finderTokens", jdbc.update("delete from finder_access_tokens where expires_at < now() "
                + "or revoked_at < now() - interval '30 days'"));
        r.put("finderEmailTokens", jdbc.update("delete from finder_email_tokens where expires_at < now() - interval '7 days'"));
        r.put("notifications", jdbc.update("delete from notifications where created_at < now() - interval '365 days'"));

        // Nicht verifizierte Konten
        r.put("unverifiedAccounts", jdbc.update("delete from users where status = 'PENDING_VERIFICATION' "
                + "and email_verified_at is null and created_at < now() - make_interval(days => ?)", unverified));

        // Endgültige Bereinigung gelöschter Konten (kaskadiert auf Gegenstände, Codes, Konversationen)
        objectKeys.addAll(jdbc.queryForList("select a.storage_key from attachments a join items i on i.id = a.item_id "
                + "where i.owner_id in (" + PURGEABLE_USERS + ")", String.class, deleted));
        objectKeys.addAll(jdbc.queryForList("select a.storage_key from attachments a join conversations c on c.id = a.conversation_id "
                + "where c.owner_id in (" + PURGEABLE_USERS + ")", String.class, deleted));
        jdbc.update("update abuse_reports set conversation_id = null, message_id = null, item_id = null, qr_code_id = null "
                + "where item_id in (select id from items where owner_id in (" + PURGEABLE_USERS + "))", deleted);
        r.put("deletedAccounts", jdbc.update("delete from users where id in (" + PURGEABLE_USERS + ")", deleted));
        return r;
    }
}
