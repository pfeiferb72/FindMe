package at.findme.qr;

public enum QrStatus {
    /** Zugeordnet und erreichbar. */
    ACTIVE,
    /** Deaktiviert (Eigentümer, Administration, Kontolöschung) – keine neue Kontaktaufnahme möglich. */
    DEACTIVATED,
    /** Vorratscode, noch keinem Gegenstand zugeordnet. */
    UNASSIGNED,
    /** Durch einen Ersatzcode abgelöst. */
    REPLACED
}
