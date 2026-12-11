package at.findme.notification;

import java.time.ZonedDateTime;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import at.findme.common.config.AppProperties;

/**
 * Versand von E-Mails im Klartextformat. Nachrichteninhalte aus Konversationen werden
 * bewusst nicht per E-Mail übertragen (Datensparsamkeit).
 *
 * <p>Asynchron versendete E-Mails werden bei vorübergehenden Fehlern des Mailservers bis zu
 * dreimal zugestellt (nach 5 s und 30 s erneut).
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);
    private static final long[] RETRY_DELAYS_MS = {5_000, 30_000};

    private final JavaMailSender sender;
    private final EmailTemplateService templates;
    private final AppProperties props;
    private final MailProperties mailProps;

    public MailService(JavaMailSender sender, EmailTemplateService templates, AppProperties props, MailProperties mailProps) {
        this.sender = sender;
        this.templates = templates;
        this.props = props;
        this.mailProps = mailProps;
    }

    @Async
    public void sendTemplate(String to, String templateCode, String language, Map<String, String> vars) {
        if (sendTemplateNow(to, templateCode, language, vars)) {
            return;
        }
        for (long delay : RETRY_DELAYS_MS) {
            if (to == null || to.isBlank() || templates.render(templateCode, language, vars).isEmpty()) {
                return;
            }
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            if (sendTemplateNow(to, templateCode, language, vars)) {
                log.info("E-Mail {} im erneuten Versuch zugestellt", templateCode);
                return;
            }
        }
        log.error("E-Mail {} endgültig nicht zugestellt (3 Versuche) – SMTP-Konfiguration prüfen", templateCode);
    }

    /** Synchroner Versand, liefert {@code true} bei Erfolg. */
    public boolean sendTemplateNow(String to, String templateCode, String language, Map<String, String> vars) {
        if (to == null || to.isBlank()) {
            return false;
        }
        var rendered = templates.render(templateCode, language, vars);
        if (rendered.isEmpty()) {
            log.error("E-Mail-Vorlage {} fehlt", templateCode);
            return false;
        }
        SimpleMailMessage msg = new SimpleMailMessage();
        msg.setFrom(props.mailFrom());
        msg.setTo(to);
        msg.setSubject(rendered.get().subject());
        msg.setText(rendered.get().body());
        try {
            sender.send(msg);
            return true;
        } catch (MailException e) {
            log.warn("E-Mail {} konnte nicht versendet werden: {}", templateCode, rootMessage(e));
            return false;
        }
    }

    /**
     * Testnachricht für die Administration. Liefert die Fehlermeldung des Mailservers oder
     * leer bei Erfolg.
     */
    public Optional<String> sendTest(String to) {
        SimpleMailMessage msg = new SimpleMailMessage();
        msg.setFrom(props.mailFrom());
        msg.setTo(to);
        msg.setSubject("FindMe & ContactMe – Test-E-Mail");
        msg.setText("""
                Diese Test-E-Mail bestätigt, dass der E-Mail-Versand von FindMe & ContactMe funktioniert.

                Server: %s
                Zeitpunkt: %s

                FindMe & ContactMe
                HNP DataTech Consulting GmbH · https://hnp-datatech.at
                """.formatted(props.baseUrl(), ZonedDateTime.now()));
        try {
            sender.send(msg);
            return Optional.empty();
        } catch (MailException e) {
            return Optional.of(rootMessage(e));
        }
    }

    /** Beschreibung des konfigurierten Mailservers (ohne Zugangsdaten). */
    public String serverDescription() {
        return mailProps.getHost() + ":" + mailProps.getPort();
    }

    /** Prüft beim Start die Verbindung zum Mailserver und protokolliert das Ergebnis. */
    @EventListener(ApplicationReadyEvent.class)
    public void checkConnectionOnStartup() {
        if (!(sender instanceof JavaMailSenderImpl impl)) {
            return;
        }
        try {
            impl.testConnection();
            log.info("Mailserver {} erreichbar, Absender {}", serverDescription(), props.mailFrom());
        } catch (Exception e) {
            log.warn("Mailserver {} nicht erreichbar oder Anmeldung fehlgeschlagen: {} – es werden keine E-Mails zugestellt",
                    serverDescription(), rootMessage(e));
        }
    }

    private static String rootMessage(Throwable e) {
        Throwable t = e;
        String message = e.getMessage();
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
            if (t.getMessage() != null) {
                message = t.getMessage();
            }
        }
        return message == null ? e.getClass().getSimpleName() : message;
    }
}
