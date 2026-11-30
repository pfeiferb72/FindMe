package at.findme.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Map;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import at.findme.common.crypto.Tokens;
import at.findme.common.settings.SettingsService;
import at.findme.notification.MailService;

/**
 * End-to-End-Ablauf über die REST-API gegen eine echte PostgreSQL-Datenbank
 * (Abnahmekriterien T01–T19, Kap. 15).
 */
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.session.SessionAutoConfiguration",
        "findme.storage.type=local",
        "findme.storage.local-path=target/test-uploads",
        "findme.cookie-secure=false",
        "findme.rate-limit-disabled=true",
        "findme.public-base-url=https://findme.test",
        "findme.security.hmac-secret=dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtMTIzNA==",
        "findme.security.encryption-key=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="})
@AutoConfigureMockMvc
class FindMeFlowIT {

    static PostgreSQLContainer<?> postgres;

    /**
     * Datenbank: In der CI eine bereitgestellte PostgreSQL-Instanz (FINDME_TEST_DB_URL),
     * lokal automatisch ein Testcontainer.
     */
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String url = System.getenv("FINDME_TEST_DB_URL");
        if (url != null && !url.isBlank()) {
            registry.add("spring.datasource.url", () -> url);
            registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("FINDME_TEST_DB_USER", "findme"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("FINDME_TEST_DB_PASSWORD", "findme"));
            return;
        }
        if (postgres == null) {
            postgres = new PostgreSQLContainer<>("postgres:16-alpine");
            postgres.start();
        }
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    SettingsService settings;

    @MockitoBean
    MailService mail;

    @BeforeEach
    void disableBotCheck() {
        jdbc.update("update system_settings set value = '0' where key = 'security.powDifficulty'");
        settings.reload();
    }

    private JsonNode body(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    @SuppressWarnings("unchecked")
    private String lastMailVar(String template, String var) {
        ArgumentCaptor<Map<String, String>> vars = ArgumentCaptor.forClass(Map.class);
        verify(mail, atLeastOnce()).sendTemplate(anyString(), eq(template), anyString(), vars.capture());
        return vars.getAllValues().get(vars.getAllValues().size() - 1).get(var);
    }

    /** Registriert, verifiziert und meldet einen Benutzer an (T01). */
    private MockHttpSession registerAndLogin(String email) throws Exception {
        mvc.perform(post("/api/auth/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Sicheres-Passwort-1\",\"language\":\"de\",\"acceptPrivacy\":true}"))
                .andExpect(status().isAccepted());
        // Anmeldung vor Bestätigung schlägt fehl
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Sicheres-Passwort-1\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
        String link = lastMailVar("VERIFY_EMAIL", "link");
        String token = link.substring(link.indexOf("token=") + 6);
        mvc.perform(post("/api/auth/verify-email").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\"}")).andExpect(status().isOk());
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/auth/login").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Sicheres-Passwort-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session.authenticated").value(true));
        return session;
    }

    private static byte[] png() throws Exception {
        BufferedImage img = new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    void completeFinderAndOwnerFlow() throws Exception {
        MockHttpSession owner = registerAndLogin("owner@findme.test");

        // T02 Gegenstand registrieren → erscheint im Dashboard; T03 Code wird automatisch erzeugt
        JsonNode item = body(mvc.perform(post("/api/items").session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemType\":\"FINDME\",\"categoryCode\":\"KEYS\",\"name\":\"Schlüsselbund\",\"greetingText\":\"Danke!\"}"))
                .andExpect(status().isCreated()).andReturn());
        long itemId = item.get("id").asLong();
        String qrToken = item.get("qrCodes").get(0).get("token").asText();
        long qrId = item.get("qrCodes").get(0).get("id").asLong();
        assertThat(qrToken).hasSize(22);
        assertThat(item.get("qrCodes").get(0).get("url").asText()).isEqualTo("https://findme.test/f/" + qrToken);
        mvc.perform(get("/api/items").session(owner)).andExpect(jsonPath("$[0].name").value("Schlüsselbund"));

        // T04 PDF, PNG, SVG
        mvc.perform(get("/api/qr/" + qrId + "/pdf?size=SMALL").session(owner))
                .andExpect(status().isOk()).andExpect(header().string("Content-Type", "application/pdf"));
        mvc.perform(get("/api/qr/" + qrId + "/png").session(owner)).andExpect(status().isOk());
        mvc.perform(get("/api/qr/" + qrId + "/svg").session(owner)).andExpect(status().isOk());
        mvc.perform(post("/api/qr/sheet").session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"qrIds\":[" + qrId + "],\"size\":\"MEDIUM\",\"copies\":20}")).andExpect(status().isOk());

        // T05 Scannen öffnet die Finder-Seite ohne personenbezogene Daten
        mvc.perform(get("/api/public/f/" + qrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ACTIVE"))
                .andExpect(jsonPath("$.greeting").value("Danke!"))
                .andExpect(jsonPath("$.ownerEmail").doesNotExist());
        mvc.perform(get("/api/public/f/doesNotExist00000000000")).andExpect(status().isNotFound());

        // T06 Nachricht ohne Registrierung
        JsonNode contact = body(mvc.perform(post("/api/public/f/" + qrToken + "/contact").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Ich habe deinen Schlüsselbund gefunden.\",\"foundLocation\":\"Stadtpark\","
                                + "\"latitude\":47.2692,\"longitude\":11.4041,\"language\":\"de\"}"))
                .andExpect(status().isCreated()).andReturn());
        String publicId = contact.get("conversationId").asText();
        String finderToken = contact.get("accessToken").asText();
        assertThat(contact.get("resumeLink").asText()).isEqualTo("https://findme.test/c/" + publicId + "#" + finderToken);

        // T07 Eigentümer wird informiert
        verify(mail, atLeastOnce()).sendTemplate(eq("owner@findme.test"), eq("NEW_CONVERSATION"), anyString(), any());
        mvc.perform(get("/api/notifications/unread-count").session(owner)).andExpect(jsonPath("$.count").value(1));

        // Eigentümer liest und antwortet
        JsonNode list = body(mvc.perform(get("/api/conversations").session(owner)).andExpect(status().isOk()).andReturn());
        long convId = list.get(0).get("id").asLong();
        assertThat(list.get(0).get("unread").asLong()).isEqualTo(1);
        mvc.perform(post("/api/conversations/" + convId + "/messages").session(owner).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"Vielen Dank! Treffen um 17 Uhr?\"}"))
                .andExpect(status().isCreated());

        // T08/T09 Finder ruft die Antwort mit seinem Token ab (Browser geschlossen → persönlicher Link)
        mvc.perform(get("/api/public/conversations/" + publicId).header("X-Finder-Token", finderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[1].body").value("Vielen Dank! Treffen um 17 Uhr?"))
                .andExpect(jsonPath("$.id").doesNotExist());
        mvc.perform(post("/api/public/conversations/" + publicId + "/session").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"" + finderToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("HttpOnly")));

        // Finder lädt ein Foto hoch – Metadaten werden entfernt
        mvc.perform(multipart("/api/public/conversations/" + publicId + "/attachments")
                        .file(new MockMultipartFile("file", "fund.png", "image/png", png()))
                        .header("X-Finder-Token", finderToken).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.attachmentIds.length()").value(1));

        // T10 Fremder scannt denselben Code: kein Zugriff auf bestehende Konversationen
        mvc.perform(get("/api/public/f/" + qrToken)).andExpect(jsonPath("$.messages").doesNotExist());
        mvc.perform(get("/api/public/conversations/" + publicId)).andExpect(status().isForbidden());
        mvc.perform(get("/api/public/conversations/" + publicId).header("X-Finder-Token", Tokens.secretToken()))
                .andExpect(status().isForbidden());

        // T18 Fremde Konversations-ID durch anderen Benutzer → verweigert
        MockHttpSession stranger = registerAndLogin("stranger@findme.test");
        mvc.perform(get("/api/conversations/" + convId).session(stranger)).andExpect(status().isNotFound());
        mvc.perform(get("/api/conversations/" + convId + "/messages").session(stranger)).andExpect(status().isNotFound());
        mvc.perform(get("/api/items/" + itemId).session(stranger)).andExpect(status().isNotFound());
        mvc.perform(get("/api/conversations/" + convId)).andExpect(status().isUnauthorized());

        // T11 Kontaktdaten freigeben: nur ausgewählte Daten sichtbar
        mvc.perform(post("/api/conversations/" + convId + "/share").session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"+43 660 1234567\",\"confirmed\":false}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/conversations/" + convId + "/share").session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"+43 660 1234567\",\"confirmed\":true}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/public/conversations/" + publicId).header("X-Finder-Token", finderToken))
                .andExpect(jsonPath("$.shares[0].phone").value("+43 660 1234567"))
                .andExpect(jsonPath("$.shares[0].email").doesNotExist())
                .andExpect(jsonPath("$.shares[0].name").doesNotExist());

        // T14 Missbrauch melden
        mvc.perform(post("/api/public/conversations/" + publicId + "/report").header("X-Finder-Token", finderToken).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"SPAM\",\"details\":\"Test\"}"))
                .andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("select count(*) from abuse_reports where status = 'OPEN'", Integer.class)).isEqualTo(1);

        // T12 Zurückerhalten
        mvc.perform(post("/api/items/" + itemId + "/status").session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RETURNED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.lostStatus").value("RETURNED"));

        // T13 Code deaktivieren → keine neue Kontaktaufnahme
        mvc.perform(post("/api/qr/" + qrId + "/deactivate").session(owner).with(csrf())).andExpect(status().isOk());
        mvc.perform(get("/api/public/f/" + qrToken)).andExpect(jsonPath("$.state").value("INACTIVE"));
        mvc.perform(post("/api/public/f/" + qrToken + "/contact").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Hallo\"}")).andExpect(status().isGone());

        // Finder widerruft seinen Zugang (SEC17)
        mvc.perform(delete("/api/public/conversations/" + publicId + "/session").header("X-Finder-Token", finderToken).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/public/conversations/" + publicId).header("X-Finder-Token", finderToken))
                .andExpect(status().isForbidden());

        // A09 Datenexport, T16 Konto löschen
        mvc.perform(get("/api/users/me/export").session(owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].name").value("Schlüsselbund"));
        mvc.perform(delete("/api/users/me").session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"Sicheres-Passwort-1\"}")).andExpect(status().isAccepted());
        assertThat(jdbc.queryForObject("select status from users where email = 'owner@findme.test'", String.class))
                .isEqualTo("DELETION_REQUESTED");
    }

    @Test
    void csrfIsRequiredForWrites() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"a@b.at\",\"password\":\"x\"}")).andExpect(status().isForbidden());
    }

    @Test
    void wrongPasswordLocksAccountTemporarily() throws Exception {
        registerAndLogin("locked@findme.test");
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"locked@findme.test\",\"password\":\"falsch-falsch-1\"}")).andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"locked@findme.test\",\"password\":\"Sicheres-Passwort-1\"}"))
                .andExpect(status().isLocked());
    }

    @Test
    void stockCodeRequiresActivationKey() throws Exception {
        MockHttpSession user = registerAndLogin("stock@findme.test");
        JsonNode item = body(mvc.perform(post("/api/items").session(user).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"itemType\":\"FINDME\",\"categoryCode\":\"ELECTRONICS\",\"name\":\"Laptop\"}")).andReturn());
        long itemId = item.get("id").asLong();

        String token = Tokens.qrToken();
        Long batch = jdbc.queryForObject("insert into qr_stock_batches (quantity, item_type) values (1, 'FINDME') returning id", Long.class);
        Long qrId = jdbc.queryForObject("insert into qr_codes (token, stock_batch_id, stock_item_type, status) "
                + "values (?, ?, 'FINDME', 'UNASSIGNED') returning id", Long.class, token, batch);
        String key = Tokens.activationKey();
        jdbc.update("insert into activation_codes (qr_code_id, code_hash) values (?, ?)", qrId,
                Tokens.sha256Hex(Tokens.normalizeActivationKey(key)));

        // Unaktivierter Code: Finder kann ihn nicht übernehmen und keine Nachricht senden
        mvc.perform(get("/api/public/f/" + token)).andExpect(jsonPath("$.state").value("UNASSIGNED"));
        mvc.perform(post("/api/public/f/" + token + "/contact").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Hallo\"}")).andExpect(status().isGone());

        // T19 falscher Schlüssel → abgelehnt, richtiger Schlüssel → zugeordnet
        mvc.perform(post("/api/qr/activate").session(user).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\",\"activationKey\":\"AAAA-BBBB-CCCC\",\"itemId\":" + itemId + "}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/qr/activate").session(user).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\",\"activationKey\":\"" + key.toLowerCase() + "\",\"itemId\":" + itemId + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        mvc.perform(get("/api/public/f/" + token)).andExpect(jsonPath("$.state").value("ACTIVE"));
    }

    @Test
    void adminAreaRequiresAdminRoleWithMfa() throws Exception {
        MockHttpSession user = registerAndLogin("plain@findme.test");
        mvc.perform(get("/api/admin/statistics").session(user)).andExpect(status().isForbidden());

        // Administrator ohne 2FA erhält keine Administrationsrechte (SEC07)
        jdbc.update("insert into user_roles (user_id, role_id) select u.id, r.id from users u, roles r "
                + "where u.email = 'plain@findme.test' and r.name = 'ADMIN'");
        MockHttpSession admin = new MockHttpSession();
        mvc.perform(post("/api/auth/login").session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"plain@findme.test\",\"password\":\"Sicheres-Passwort-1\"}"))
                .andExpect(jsonPath("$.session.adminMfaRequired").value(true));
        mvc.perform(get("/api/admin/statistics").session(admin)).andExpect(status().isForbidden());
    }

    @Autowired
    at.findme.retention.RetentionService retention;

    @Test
    void retentionRunsWithoutErrors() {
        jdbc.update("update system_settings set value = '0' where key = 'retention.closedConversationDays'");
        settings.reload();
        assertThat(retention.run()).containsKeys("conversations", "scanEvents", "deletedAccounts", "storageObjects");
        jdbc.update("update system_settings set value = '90' where key = 'retention.closedConversationDays'");
        settings.reload();
    }
}
