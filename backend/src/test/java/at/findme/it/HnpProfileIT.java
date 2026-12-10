package at.findme.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

import at.findme.notification.MailService;

/** Profil "hnp": Administrator und Testbenutzer werden aus der Konfiguration angelegt. */
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.session.SessionAutoConfiguration",
        "findme.storage.type=local",
        "findme.storage.local-path=target/test-uploads",
        "findme.cookie-secure=false",
        "findme.rate-limit-disabled=true",
        "findme.public-base-url=https://findme.test",
        "findme.security.hmac-secret=dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtMTIzNA==",
        "findme.security.encryption-key=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
        "findme.bootstrap-admin.email=admin@hnp.test",
        "findme.bootstrap-admin.password=Admin-Test-Passwort-7",
        "findme.test-user.email=tester@hnp.test",
        "findme.test-user.password=Tester-Test-Passwort-7"})
@ActiveProfiles("hnp")
@AutoConfigureMockMvc
class HnpProfileIT {

    static PostgreSQLContainer<?> postgres;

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
    JdbcTemplate jdbc;

    @MockitoBean
    MailService mail;

    @Test
    void legtAdministratorUndTestbenutzerAn() throws Exception {
        List<String> adminRoles = jdbc.queryForList("select r.name from users u join user_roles ur on ur.user_id = u.id "
                + "join roles r on r.id = ur.role_id where u.email = 'admin@hnp.test'", String.class);
        assertThat(adminRoles).contains("ADMIN", "USER");

        assertThat(jdbc.queryForObject("select status from users where email = 'tester@hnp.test'", String.class))
                .isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("select count(*) from items i join users u on u.id = i.owner_id "
                + "where u.email = 'tester@hnp.test'", Integer.class)).isEqualTo(2);

        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"tester@hnp.test\",\"password\":\"Tester-Test-Passwort-7\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session.authenticated").value(true));
        // Administrator: Passwort korrekt, Administration erst nach Einrichtung der Zwei-Faktor-Authentifizierung
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@hnp.test\",\"password\":\"Admin-Test-Passwort-7\"}"))
                .andExpect(status().isOk());
    }
}
