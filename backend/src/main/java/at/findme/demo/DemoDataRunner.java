package at.findme.demo;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.config.AppProperties;
import at.findme.common.crypto.Base32;
import at.findme.common.crypto.SecretCipher;
import at.findme.item.ItemDto;
import at.findme.item.ItemRequest;
import at.findme.item.ItemService;
import at.findme.plan.PlanService;
import at.findme.user.AuthService;
import at.findme.user.Role;
import at.findme.user.User;
import at.findme.user.UserProfile;
import at.findme.user.UserProfileRepository;
import at.findme.user.UserRepository;
import at.findme.user.UserStatus;

/**
 * Beispieldaten und Demo-Benutzer (Lieferumfang Kap. 16). Nur im Profil {@code demo} aktiv.
 * Die Zugangsdaten sind öffentlich dokumentiert – niemals produktiv verwenden.
 */
@Component
@Profile("demo")
@Order(2)
public class DemoDataRunner implements ApplicationRunner {

    public static final String DEMO_PASSWORD = "FindMe-Demo-2026!";
    public static final String DEMO_USER = "demo@findme.example";
    public static final String DEMO_ADMIN = "admin@findme.example";
    public static final String DEMO_MODERATOR = "moderator@findme.example";
    /** Öffentlich bekannter TOTP-Schlüssel für die Demo-Konten mit Administrationsrechten. */
    public static final String DEMO_TOTP_SECRET = "JBSWY3DPEHPK3PXP";

    private static final Logger log = LoggerFactory.getLogger(DemoDataRunner.class);

    private final UserRepository users;
    private final UserProfileRepository profiles;
    private final AuthService auth;
    private final PlanService plans;
    private final ItemService items;
    private final SecretCipher cipher;
    private final JdbcTemplate jdbc;
    private final AppProperties props;
    private final boolean allowPublic;

    public DemoDataRunner(UserRepository users, UserProfileRepository profiles, AuthService auth, PlanService plans,
                          ItemService items, SecretCipher cipher, JdbcTemplate jdbc, AppProperties props,
                          @Value("${findme.allow-public-demo:false}") boolean allowPublic) {
        this.props = props;
        this.allowPublic = allowPublic;
        this.users = users;
        this.profiles = profiles;
        this.auth = auth;
        this.plans = plans;
        this.items = items;
        this.cipher = cipher;
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!allowPublic && !isLocal(props.baseUrl())) {
            throw new IllegalStateException("Das Demo-Profil legt Konten mit öffentlich bekannten Passwörtern an und ist nur "
                    + "für lokale Adressen zulässig (FINDME_PUBLIC_BASE_URL=" + props.baseUrl() + "). FINDME_PROFILES "
                    + "leer lassen (Produktion) oder \"hnp\" verwenden (Testsystem).");
        }
        if (users.emailExists(DEMO_USER)) {
            return;
        }
        log.warn("Demo-Profil aktiv: Beispieldaten werden angelegt (Passwort {}). Nicht produktiv verwenden!", DEMO_PASSWORD);

        privileged(DEMO_ADMIN, "Ada", "Admin", Role.ADMIN);
        privileged(DEMO_MODERATOR, "Moritz", "Moderator", Role.MODERATOR);

        User demo = auth.createUser(DEMO_USER, DEMO_PASSWORD, UserStatus.ACTIVE, Role.USER);
        UserProfile p = new UserProfile(demo.getId(), "de");
        p.setFirstName("Max");
        p.setLastName("Mustermann");
        p.setPhone("+43 660 1234567");
        p.setContactEmail(DEMO_USER);
        profiles.save(p);
        plans.assign(demo.getId(), "PREMIUM", "Demo");

        ItemDto keys = items.create(demo.getId(), request("FINDME", "KEYS", "Schlüsselbund",
                "Drei Schlüssel mit rotem Anhänger", "Danke, dass du meinen Schlüsselbund gefunden hast!", "20 € Finderlohn"));
        items.setStatus(keys.id(), demo.getId(), "LOST");
        items.create(demo.getId(), request("FINDME", "ELECTRONICS", "MacBook", "Silbernes MacBook Air", null, null));
        items.create(demo.getId(), request("FINDME", "BICYCLE", "Fahrrad", "Blaues Trekkingrad", null, null));
        ItemDto suitcase = items.create(demo.getId(), request("FINDME", "LUGGAGE", "Reisekoffer", "Grauer Hartschalenkoffer",
                "Dieser Koffer gehört zu einer Reise – danke fürs Melden!", null));
        items.setStatus(suitcase.id(), demo.getId(), "LOST");
        items.setStatus(suitcase.id(), demo.getId(), "RETURNED");
        items.create(demo.getId(), request("CONTACTME", "VEHICLE", "Auto", "Schwarzer Kombi",
                "Parke ich falsch oder blockiere ich etwas? Schreib mir kurz – ich komme sofort.", null));

        createDemoConversation(demo.getId(), keys);
        log.warn("Demo-Konten: {} / {} / {} – Passwort {}; TOTP-Schlüssel für Admin/Moderator: {}",
                DEMO_USER, DEMO_ADMIN, DEMO_MODERATOR, DEMO_PASSWORD, DEMO_TOTP_SECRET);
    }

    static boolean isLocal(String baseUrl) {
        try {
            String host = java.net.URI.create(baseUrl).getHost();
            return host != null && (host.equals("localhost") || host.equals("127.0.0.1") || host.equals("[::1]")
                    || host.equals("::1") || host.endsWith(".localhost") || host.endsWith(".test"));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private void privileged(String email, String first, String last, String role) {
        User u = auth.createUser(email, DEMO_PASSWORD, UserStatus.ACTIVE, Role.USER, role);
        u.setTotpSecretEnc(cipher.encrypt(Base32.decode(DEMO_TOTP_SECRET)));
        u.setTotpEnabled(true);
        users.save(u);
        UserProfile p = new UserProfile(u.getId(), "de");
        p.setFirstName(first);
        p.setLastName(last);
        profiles.save(p);
        plans.assign(u.getId(), "BUSINESS", "Demo");
    }

    private static ItemRequest request(String type, String category, String name, String description, String greeting,
                                       String reward) {
        return new ItemRequest(type, category, name, description, null, greeting, reward, true,
                new ItemDto.Visibility(true, false, false, true, true, true), null);
    }

    private void createDemoConversation(long ownerId, ItemDto keys) {
        Long qrId = keys.qrCodes().isEmpty() ? null : keys.qrCodes().get(0).id();
        Instant start = Instant.now().minus(2, ChronoUnit.HOURS);
        Long convId = jdbc.queryForObject("insert into conversations (public_id, item_id, qr_code_id, owner_id, "
                        + "found_location_text, created_at, last_activity_at) values (?, ?, ?, ?, ?, ?, ?) returning id",
                Long.class, "DemoKonversation000001", keys.id(), qrId, ownerId, "Stadtpark, Bank beim Eingang",
                java.sql.Timestamp.from(start), java.sql.Timestamp.from(start.plus(72, ChronoUnit.MINUTES)));
        List<Object[]> msgs = List.of(
                new Object[] {"FINDER", "Hallo! Ich habe deinen Schlüsselbund im Stadtpark gefunden.", 0},
                new Object[] {"OWNER", "Vielen Dank! Könnten wir uns heute beim Eingang treffen?", 45},
                new Object[] {"FINDER", "Ja, gerne. Um 17 Uhr würde es passen.", 72});
        for (Object[] m : msgs) {
            jdbc.update("insert into messages (conversation_id, sender, body, created_at) values (?, ?, ?, ?)", convId, m[0], m[1],
                    java.sql.Timestamp.from(start.plus((Integer) m[2], ChronoUnit.MINUTES)));
        }
        jdbc.update("update conversations set owner_last_read_at = ? where id = ?",
                java.sql.Timestamp.from(start.plus(50, ChronoUnit.MINUTES)), convId);
    }
}
