package at.findme.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.config.AppProperties;
import at.findme.common.error.ApiException;
import at.findme.item.ItemDto;
import at.findme.item.ItemRequest;
import at.findme.item.ItemService;
import at.findme.plan.PlanService;
import at.findme.user.AuthService;
import at.findme.user.PasswordPolicy;
import at.findme.user.Role;
import at.findme.user.User;
import at.findme.user.UserProfile;
import at.findme.user.UserProfileRepository;
import at.findme.user.UserRepository;
import at.findme.user.UserStatus;

/**
 * Profil {@code hnp}: Test- und Abnahmesystem der HNP DataTech Consulting GmbH.
 *
 * <p>Legt – anders als das Demo-Profil – keine öffentlich bekannten Konten an. Alle Zugangsdaten
 * kommen aus der Umgebung (.env):
 * <ul>
 *   <li>Administrator: {@code FINDME_ADMIN_EMAIL} / {@code FINDME_ADMIN_PASSWORD}. Die
 *       Zwei-Faktor-Authentifizierung wird bei der ersten Anmeldung mit der eigenen Authenticator-App
 *       eingerichtet; erst danach ist die Administration nutzbar.</li>
 *   <li>Testbenutzer: {@code FINDME_TEST_USER_EMAIL} / {@code FINDME_TEST_USER_PASSWORD}, sofort aktiv
 *       (ohne Bestätigungs-E-Mail), Tarif Premium, mit je einem FindMe- und ContactMe-Gegenstand.</li>
 * </ul>
 * Bereits vorhandene Konten werden nicht verändert – der Lauf ist beliebig oft wiederholbar.
 */
@Component
@Profile("hnp")
@Order(2)
public class HnpSeedRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(HnpSeedRunner.class);

    private final AppProperties props;
    private final UserRepository users;
    private final UserProfileRepository profiles;
    private final AuthService auth;
    private final PlanService plans;
    private final ItemService items;
    private final String testEmail;
    private final String testPassword;

    public HnpSeedRunner(AppProperties props, UserRepository users, UserProfileRepository profiles, AuthService auth,
                         PlanService plans, ItemService items,
                         @Value("${findme.test-user.email:}") String testEmail,
                         @Value("${findme.test-user.password:}") String testPassword) {
        this.props = props;
        this.users = users;
        this.profiles = profiles;
        this.auth = auth;
        this.plans = plans;
        this.items = items;
        this.testEmail = testEmail == null ? "" : testEmail.trim();
        this.testPassword = testPassword == null ? "" : testPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seedAdmin();
        seedTestUser();
    }

    private void seedAdmin() {
        AppProperties.BootstrapAdmin b = props.bootstrapAdmin();
        String email = b == null || b.email() == null ? "" : b.email().trim();
        String password = b == null || b.password() == null ? "" : b.password();
        if (email.isEmpty() || password.isEmpty()) {
            log.error("Profil hnp: FINDME_ADMIN_EMAIL und FINDME_ADMIN_PASSWORD sind nicht gesetzt – kein Administrator angelegt.");
            return;
        }
        if (users.emailExists(email)) {
            return;
        }
        if (!acceptable(password, email, "FINDME_ADMIN_PASSWORD")) {
            return;
        }
        User admin = auth.createUser(email, password, UserStatus.ACTIVE, Role.USER, Role.ADMIN);
        UserProfile p = new UserProfile(admin.getId(), "de");
        p.setFirstName("HNP");
        p.setLastName("Administrator");
        profiles.save(p);
        plans.assign(admin.getId(), "BUSINESS", "HNP");
        log.warn("Profil hnp: Administrator {} angelegt. Bei der ersten Anmeldung die Zwei-Faktor-Authentifizierung "
                + "einrichten – erst danach ist die Administration nutzbar.", email);
    }

    private void seedTestUser() {
        if (testEmail.isEmpty() || testPassword.isEmpty()) {
            log.error("Profil hnp: FINDME_TEST_USER_EMAIL und FINDME_TEST_USER_PASSWORD sind nicht gesetzt – kein Testbenutzer angelegt.");
            return;
        }
        if (users.emailExists(testEmail)) {
            return;
        }
        if (!acceptable(testPassword, testEmail, "FINDME_TEST_USER_PASSWORD")) {
            return;
        }
        User user = auth.createUser(testEmail, testPassword, UserStatus.ACTIVE, Role.USER);
        UserProfile p = new UserProfile(user.getId(), "de");
        p.setFirstName("HNP");
        p.setLastName("Testbenutzer");
        p.setContactEmail(testEmail);
        profiles.save(p);
        plans.assign(user.getId(), "PREMIUM", "HNP");

        items.create(user.getId(), request("FINDME", "ELECTRONICS", "Laptop (Test)",
                "Testgegenstand der HNP DataTech Consulting GmbH",
                "Danke, dass du meinen Laptop gefunden hast! Schreib mir bitte kurz."));
        items.create(user.getId(), request("CONTACTME", "VEHICLE", "Firmenauto (Test)",
                "Testgegenstand der HNP DataTech Consulting GmbH",
                "Parke ich falsch oder blockiere ich etwas? Schreib mir kurz – ich komme sofort."));
        log.warn("Profil hnp: Testbenutzer {} mit zwei Testgegenständen angelegt.", testEmail);
    }

    private static boolean acceptable(String password, String email, String variable) {
        try {
            PasswordPolicy.check(password, email);
            return true;
        } catch (ApiException e) {
            log.error("Profil hnp: {} erfüllt die Passwortregeln nicht ({}) – Konto {} nicht angelegt.",
                    variable, e.getMessage(), email);
            return false;
        }
    }

    private static ItemRequest request(String type, String category, String name, String description, String greeting) {
        return new ItemRequest(type, category, name, description, null, greeting, null, true,
                new ItemDto.Visibility(true, false, false, true, true, true), null);
    }
}
