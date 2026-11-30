package at.findme.common.crypto;

import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Zeitbasierte Einmalpasswörter nach RFC 6238 (HMAC-SHA1, 6 Stellen, 30 s). */
public final class Totp {

    public static final int DIGITS = 6;
    public static final long STEP_SECONDS = 30;
    public static final int SECRET_BYTES = 20;

    private Totp() {
    }

    public static byte[] newSecret() {
        return Tokens.randomBytes(SECRET_BYTES);
    }

    public static String code(byte[] secret, long counter) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array());
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            int otp = binary % 1_000_000;
            return String.format("%06d", otp);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static long counterAt(long epochSeconds) {
        return Math.floorDiv(epochSeconds, STEP_SECONDS);
    }

    /**
     * Prüft einen Code mit einem Toleranzfenster von ±{@code window} Zeitschritten.
     *
     * @return der akzeptierte Zähler oder -1
     */
    public static long verify(byte[] secret, String code, long epochSeconds, int window) {
        if (code == null) {
            return -1;
        }
        String c = code.replace(" ", "").trim();
        if (c.length() != DIGITS || !c.chars().allMatch(Character::isDigit)) {
            return -1;
        }
        long counter = counterAt(epochSeconds);
        for (int i = -window; i <= window; i++) {
            if (Tokens.constantTimeEquals(code(secret, counter + i), c)) {
                return counter + i;
            }
        }
        return -1;
    }

    public static String otpauthUri(String issuer, String account, String base32Secret) {
        String label = enc(issuer) + ":" + enc(account);
        return "otpauth://totp/" + label + "?secret=" + base32Secret + "&issuer=" + enc(issuer)
                + "&algorithm=SHA1&digits=" + DIGITS + "&period=" + STEP_SECONDS;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
