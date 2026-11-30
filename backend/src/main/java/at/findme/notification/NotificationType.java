package at.findme.notification;

/** Ereignisse gemäß Kap. 5.8. */
public enum NotificationType {
    NEW_CONVERSATION,
    NEW_MESSAGE,
    ITEM_RETURNED,
    CONTACT_SHARED,
    SECURITY_ALERT,
    SYSTEM_MESSAGE,
    /** Optional: Aufruf eines QR-Codes (standardmäßig aus, Kap. 5.8). */
    QR_SCANNED
}
