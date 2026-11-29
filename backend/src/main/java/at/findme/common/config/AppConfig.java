package at.findme.common.config;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Base64;
import java.util.concurrent.Executor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import at.findme.common.crypto.ProofOfWork;
import at.findme.common.crypto.SecretCipher;
import at.findme.common.crypto.Tokens;
import at.findme.common.ratelimit.RateLimiter;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;

@Configuration
public class AppConfig {

    private static final Logger log = LoggerFactory.getLogger(AppConfig.class);

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    /** Argon2id gemäß SEC02. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    public SecretCipher secretCipher(AppProperties props) {
        String key = props.security() == null ? null : props.security().encryptionKey();
        if (key == null || key.isBlank()) {
            log.warn("FINDME_ENCRYPTION_KEY ist nicht gesetzt – es wird ein flüchtiger Schlüssel verwendet. "
                    + "Eingerichtete Zwei-Faktor-Geheimnisse sind nach einem Neustart unbrauchbar. Nur für Tests!");
            return new SecretCipher(Tokens.randomBytes(32));
        }
        return SecretCipher.fromBase64(key);
    }

    @Bean
    public HmacKey hmacKey(AppProperties props) {
        String secret = props.security() == null ? null : props.security().hmacSecret();
        if (secret == null || secret.isBlank()) {
            log.warn("FINDME_HMAC_SECRET ist nicht gesetzt – es wird ein flüchtiges Geheimnis verwendet. Nur für Tests!");
            return new HmacKey(Tokens.randomBytes(32));
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(secret.trim());
        } catch (IllegalArgumentException e) {
            bytes = secret.getBytes(StandardCharsets.UTF_8);
        }
        if (bytes.length < 32) {
            throw new IllegalStateException("FINDME_HMAC_SECRET muss mindestens 32 Byte lang sein");
        }
        return new HmacKey(bytes);
    }

    @Bean
    public ProofOfWork proofOfWork(HmacKey key) {
        return new ProofOfWork(key.bytes());
    }

    @Bean
    public RateLimiter rateLimiter() {
        return new RateLimiter(200_000);
    }

    @Bean(name = "taskExecutor")
    public Executor taskExecutor() {
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setCorePoolSize(2);
        ex.setMaxPoolSize(8);
        ex.setQueueCapacity(1000);
        ex.setThreadNamePrefix("findme-async-");
        ex.initialize();
        return ex;
    }

    @Bean
    public OpenAPI findMeOpenApi() {
        return new OpenAPI().info(new Info()
                .title("FindMe & ContactMe REST-API")
                .version("1.0")
                .description("QR-Code-basierte Plattform zur anonymen Kontaktaufnahme und Rückgabe verlorener Gegenstände. "
                        + "Schreibende Aufrufe benötigen das CSRF-Token (Cookie XSRF-TOKEN → Header X-XSRF-TOKEN).")
                .contact(new Contact().name("HNP DataTech Consulting GmbH").url("https://hnp-datatech.at"))
                .license(new License().name("Proprietär")));
    }

    /** Geheimer Schlüssel für HMAC-Operationen. */
    public record HmacKey(byte[] bytes) {
    }
}
