package at.findme.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.config.AppProperties;
import at.findme.plan.PlanService;
import at.findme.user.AuthService;
import at.findme.user.Role;
import at.findme.user.User;
import at.findme.user.UserProfile;
import at.findme.user.UserProfileRepository;
import at.findme.user.UserRepository;
import at.findme.user.UserStatus;

/**
 * Legt beim ersten Start einen Administrator an, sofern FINDME_ADMIN_EMAIL und
 * FINDME_ADMIN_PASSWORD gesetzt sind und noch kein Administrator existiert. Die
 * Administrationsrechte werden erst nach Einrichtung der Zwei-Faktor-Authentifizierung wirksam.
 */
@Component
@Order(1)
public class BootstrapAdminRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminRunner.class);

    private final AppProperties props;
    private final UserRepository users;
    private final UserProfileRepository profiles;
    private final AuthService auth;
    private final PlanService plans;

    public BootstrapAdminRunner(AppProperties props, UserRepository users, UserProfileRepository profiles,
                                AuthService auth, PlanService plans) {
        this.props = props;
        this.users = users;
        this.profiles = profiles;
        this.auth = auth;
        this.plans = plans;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AppProperties.BootstrapAdmin b = props.bootstrapAdmin();
        if (b == null || b.email() == null || b.email().isBlank() || b.password() == null || b.password().isBlank()) {
            return;
        }
        if (users.countWithRole(Role.ADMIN) > 0 || users.emailExists(b.email())) {
            return;
        }
        User admin = auth.createUser(b.email(), b.password(), UserStatus.ACTIVE, Role.USER, Role.ADMIN);
        profiles.save(new UserProfile(admin.getId(), "de"));
        plans.assign(admin.getId(), "BUSINESS", "Bootstrap");
        log.warn("Administrator {} angelegt. Bitte nach der ersten Anmeldung die Zwei-Faktor-Authentifizierung "
                + "einrichten – erst danach ist der Administrationsbereich nutzbar.", b.email());
    }
}
