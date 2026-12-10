package at.findme;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import at.findme.common.config.AppProperties;

/**
 * FindMe – modularer Monolith. Die fachlichen Module liegen in eigenen Paketen
 * (user, item, qr, conversation, notification, abuse, admin, …) und kommunizieren
 * ausschließlich über ihre Service-Klassen.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableConfigurationProperties(AppProperties.class)
@EnableScheduling
@EnableAsync
public class FindMeApplication {

    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");
        SpringApplication.run(FindMeApplication.class, args);
    }
}
