package at.findme.notification;

import java.time.Instant;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import at.findme.user.User;
import at.findme.user.UserProfile;
import at.findme.user.UserProfileRepository;
import at.findme.user.UserRepository;
import at.findme.user.UserStatus;

/**
 * Erzeugt interne Benachrichtigungen und versendet – abhängig von den Präferenzen des
 * Benutzers – E-Mails (Matrix Kap. 5.8). Sicherheitswarnungen werden immer per E-Mail versendet.
 */
@Service
public class NotificationService {

    private final NotificationRepository notifications;
    private final UserRepository users;
    private final UserProfileRepository profiles;
    private final MailService mail;

    public NotificationService(NotificationRepository notifications, UserRepository users,
                               UserProfileRepository profiles, MailService mail) {
        this.notifications = notifications;
        this.users = users;
        this.profiles = profiles;
        this.mail = mail;
    }

    @Transactional
    public void notifyUser(long userId, NotificationType type, String titleDe, String titleEn, String body,
                           String link, String emailTemplate, Map<String, String> vars) {
        User user = users.findById(userId).orElse(null);
        if (user == null || user.getStatus() == UserStatus.DELETION_REQUESTED) {
            return;
        }
        UserProfile profile = profiles.findById(userId).orElse(null);
        String lang = profile == null ? "de" : profile.getPreferredLanguage();
        Notification n = new Notification(userId, type, "en".equals(lang) ? titleEn : titleDe, body, link);
        if (emailTemplate != null && user.getEmailVerifiedAt() != null && wantsEmail(type, profile)) {
            mail.sendTemplate(user.getEmail(), emailTemplate, lang, vars);
            n.setEmailedAt(Instant.now());
        }
        notifications.save(n);
    }

    static boolean wantsEmail(NotificationType type, UserProfile p) {
        if (type == NotificationType.SECURITY_ALERT || type == NotificationType.QR_SCANNED) {
            return true;
        }
        if (p == null) {
            return type == NotificationType.NEW_CONVERSATION || type == NotificationType.NEW_MESSAGE;
        }
        return switch (type) {
            case NEW_CONVERSATION -> p.isNotifyEmailNewConversation();
            case NEW_MESSAGE -> p.isNotifyEmailNewMessage();
            case ITEM_RETURNED -> p.isNotifyEmailItemReturned();
            case CONTACT_SHARED -> p.isNotifyEmailContactShared();
            case SYSTEM_MESSAGE -> p.isNotifyEmailSystem();
            case SECURITY_ALERT, QR_SCANNED -> true;
        };
    }

    /** Sicherheitswarnung (Passwortänderung, Kontosperre, 2FA-Änderung …). */
    @Transactional
    public void securityAlert(long userId, String eventDe, String eventEn) {
        UserProfile profile = profiles.findById(userId).orElse(null);
        String lang = profile == null ? "de" : profile.getPreferredLanguage();
        notifyUser(userId, NotificationType.SECURITY_ALERT, "Sicherheitshinweis", "Security notice",
                "en".equals(lang) ? eventEn : eventDe, "/app/settings", "SECURITY_ALERT",
                Map.of("event", "en".equals(lang) ? eventEn : eventDe, "time", Instant.now().toString()));
    }
}
