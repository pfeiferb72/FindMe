package at.findme.notification;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import at.findme.common.config.AppProperties;

/**
 * Versand von E-Mails im Klartextformat. Nachrichteninhalte aus Konversationen werden
 * bewusst nicht per E-Mail übertragen (Datensparsamkeit).
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final JavaMailSender sender;
    private final EmailTemplateService templates;
    private final AppProperties props;

    public MailService(JavaMailSender sender, EmailTemplateService templates, AppProperties props) {
        this.sender = sender;
        this.templates = templates;
        this.props = props;
    }

    @Async
    public void sendTemplate(String to, String templateCode, String language, Map<String, String> vars) {
        sendTemplateNow(to, templateCode, language, vars);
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
            log.warn("E-Mail {} konnte nicht versendet werden: {}", templateCode, e.getMessage());
            return false;
        }
    }
}
