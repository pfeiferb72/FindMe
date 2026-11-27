package at.findme.qr;

/** Verfügbare Etikettengrößen (C05) in Millimetern. */
public enum LabelSize {
    /** Kleine Aufkleber, z. B. für Schlüssel oder Kopfhörer. */
    SMALL(32, 44),
    /** Standardgröße für Laptop, Fahrrad, Geldtasche. */
    MEDIUM(48, 64),
    /** Große Etiketten, z. B. Gepäck oder Fahrzeug-Karte. */
    LARGE(70, 92);

    private final double widthMm;
    private final double heightMm;

    LabelSize(double widthMm, double heightMm) {
        this.widthMm = widthMm;
        this.heightMm = heightMm;
    }

    public double widthMm() {
        return widthMm;
    }

    public double heightMm() {
        return heightMm;
    }

    public static LabelSize parse(String value) {
        if (value == null || value.isBlank()) {
            return MEDIUM;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return MEDIUM;
        }
    }
}
