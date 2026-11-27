package at.findme.common.crypto;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Erzeugung und Prüfung zufälliger Kennungen.
 *
 * <p>Öffentliche QR-Kennungen und Zugangstoken werden aus {@link SecureRandom} erzeugt und in
 * Base62 kodiert. 16 Byte (128 Bit) ergeben 22 Zeichen, 32 Byte (256 Bit) 43 Zeichen.</p>
 */
public final class Tokens {

    private static final char[] BASE62 =
            "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final BigInteger SIXTY_TWO = BigInteger.valueOf(62);

    /** Öffentliche QR-Kennung: 128 Bit Entropie (SEC03). */
    public static final int QR_TOKEN_BYTES = 16;
    /** Geheimes Zugangstoken (Finder-Zugang, Einmal-Links): 256 Bit. */
    public static final int SECRET_TOKEN_BYTES = 32;

    private Tokens() {
    }

    public static byte[] randomBytes(int length) {
        byte[] b = new byte[length];
        RANDOM.nextBytes(b);
        return b;
    }

    /** Zufällige Kennung mit {@code bytes} Byte Entropie in Base62 fester Länge. */
    public static String randomBase62(int bytes) {
        return base62(randomBytes(bytes), base62Length(bytes));
    }

    public static String qrToken() {
        return randomBase62(QR_TOKEN_BYTES);
    }

    public static String secretToken() {
        return randomBase62(SECRET_TOKEN_BYTES);
    }

    /** Länge der Base62-Darstellung für n Byte: ceil(8n / log2(62)). */
    static int base62Length(int bytes) {
        return (int) Math.ceil(bytes * 8 / (Math.log(62) / Math.log(2)));
    }

    static String base62(byte[] data, int length) {
        BigInteger value = new BigInteger(1, data);
        char[] out = new char[length];
        for (int i = length - 1; i >= 0; i--) {
            BigInteger[] qr = value.divideAndRemainder(SIXTY_TWO);
            out[i] = BASE62[qr[1].intValue()];
            value = qr[0];
        }
        return new String(out);
    }

    /** Erlaubte Zeichen einer Base62-Kennung – verhindert unnötige DB-Abfragen mit Müll. */
    public static boolean isWellFormed(String token, int minLength, int maxLength) {
        if (token == null || token.length() < minLength || token.length() > maxLength) {
            return false;
        }
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    public static String sha256Hex(String value) {
        return HexFormat.of().formatHex(sha256(value.getBytes(StandardCharsets.UTF_8)));
    }

    public static byte[] sha256(byte[] value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Gut lesbarer Aktivierungsschlüssel für Vorratscodes, z. B. {@code K7PD-M2XQ-9WHT}.
     * Alphabet ohne leicht verwechselbare Zeichen (0/O, 1/I/L). 12 Zeichen ≈ 60 Bit.
     */
    public static String activationKey() {
        final char[] alphabet = "23456789ABCDEFGHJKMNPQRSTUVWXYZ".toCharArray();
        StringBuilder sb = new StringBuilder(14);
        for (int i = 0; i < 12; i++) {
            if (i > 0 && i % 4 == 0) {
                sb.append('-');
            }
            sb.append(alphabet[RANDOM.nextInt(alphabet.length)]);
        }
        return sb.toString();
    }

    /** Normalisiert eine Benutzereingabe eines Aktivierungsschlüssels (Groß, ohne Trenner). */
    public static String normalizeActivationKey(String input) {
        if (input == null) {
            return "";
        }
        return input.toUpperCase().replaceAll("[^0-9A-Z]", "");
    }
}
