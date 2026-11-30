package at.findme.user;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Export sämtlicher personenbezogener Daten eines Kontos (A09, Art. 15/20 DSGVO). */
@Service
public class DataExportService {

    private final JdbcTemplate jdbc;

    public DataExportService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> export(long userId) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("exportedAt", Instant.now().toString());
        out.put("format", "findme-personal-data-export/v1");
        out.put("account", one("select id, email, status, email_verified_at, totp_enabled, last_login_at, created_at, "
                + "updated_at, deletion_requested_at from users where id = ?", userId));
        out.put("roles", jdbc.queryForList("select r.name from user_roles ur join roles r on r.id = ur.role_id where ur.user_id = ?",
                String.class, userId));
        out.put("profile", one("select first_name, last_name, phone, contact_email, preferred_language, "
                + "notify_email_new_conversation, notify_email_new_message, notify_email_item_returned, "
                + "notify_email_contact_shared, notify_email_system, updated_at from user_profiles where user_id = ?", userId));
        out.put("subscriptions", jdbc.queryForList("select p.code as plan, s.status, s.started_at, s.ends_at from subscriptions s "
                + "join plans p on p.id = s.plan_id where s.user_id = ? order by s.started_at", userId));
        out.put("items", jdbc.queryForList("select i.id, i.item_type, c.code as category, i.name, i.description, i.serial_number, "
                + "i.greeting_text, i.finder_reward, i.lost_status, i.lost_since, i.returned_at, i.active, i.show_name, "
                + "i.show_description, i.show_photo, i.show_category, i.show_reward, i.show_lost_status, i.created_at, "
                + "i.updated_at, i.deleted_at from items i join item_categories c on c.id = i.category_id "
                + "where i.owner_id = ? order by i.id", userId));
        out.put("qrCodes", jdbc.queryForList("select q.id, q.item_id, q.token, q.status, q.label_text, q.scan_count, "
                + "q.last_scanned_at, q.created_at, q.deactivated_at from qr_codes q join items i on i.id = q.item_id "
                + "where i.owner_id = ? order by q.id", userId));
        List<Map<String, Object>> conversations = jdbc.queryForList("select id, public_id, item_id, status, closed_by, "
                + "closed_at, found_location_text, created_at, last_activity_at from conversations where owner_id = ? order by id", userId);
        for (Map<String, Object> c : conversations) {
            Object id = c.get("id");
            c.put("messages", jdbc.queryForList("select sender, body, latitude, longitude, created_at from messages "
                    + "where conversation_id = ? order by created_at", id));
            c.put("contactShares", jdbc.queryForList("select party, shared_name, shared_email, shared_phone, created_at, "
                    + "revoked_at from contact_shares where conversation_id = ? order by created_at", id));
        }
        out.put("conversations", conversations);
        out.put("notifications", jdbc.queryForList("select type, title, body, read_at, created_at from notifications "
                + "where user_id = ? order by created_at", userId));
        out.put("abuseReportsFiled", jdbc.queryForList("select reason, details, status, created_at from abuse_reports "
                + "where reporter_user_id = ? order by created_at", userId));
        out.put("securityEvents", jdbc.queryForList("select event_type, details, created_at from security_events "
                + "where user_id = ? order by created_at", userId));
        return out;
    }

    private Map<String, Object> one(String sql, Object... args) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, args);
        return rows.isEmpty() ? Map.of() : rows.get(0);
    }
}
