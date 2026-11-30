package at.findme.common.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Datenschutzfreundlicher Bot-Schutz ohne Drittanbieter (SEC09).
 *
 * <p>Der Server stellt eine signierte Aufgabe {@code <ablaufSek>.<schwierigkeit>.<zufall>.<hmac>}.
 * Der Browser sucht eine Zahl {@code nonce}, sodass {@code SHA-256(challenge + ":" + nonce)}
 * mit mindestens {@code schwierigkeit} Null-Bits beginnt. Die Prüfung ist zustandslos bis auf
 * eine Liste bereits eingelöster Aufgaben (Schutz gegen Wiederverwendung).</p>
 */
public final class ProofOfWork {

    public static final long VALIDITY_SECONDS = 600;

    private final byte[] hmacKey;
    private final Map<String, Long> used = new ConcurrentHashMap<>();

    public ProofOfWork(byte[] hmacKey) {
        this.hmacKey = hmacKey.clone();
    }

    public String issue(int difficulty, long nowEpochSeconds) {
        String payload = (nowEpochSeconds + VALIDITY_SECONDS) + "." + difficulty + "." + Tokens.randomBase62(12);
        return payload + "." + sign(payload);
    }

    /** Ergebnis einer Prüfung. */
    public enum Result { OK, MALFORMED, BAD_SIGNATURE, EXPIRED, REUSED, INSUFFICIENT, TOO_EASY }

    public Result verify(String challenge, String nonce, int requiredDifficulty, long nowEpochSeconds) {
        if (challenge == null || nonce == null || nonce.length() > 20 || challenge.length() > 200) {
            return Result.MALFORMED;
        }
        String[] parts = challenge.split("\\.");
        if (parts.length != 4) {
            return Result.MALFORMED;
        }
        String payload = parts[0] + "." + parts[1] + "." + parts[2];
        if (!Tokens.constantTimeEquals(sign(payload), parts[3])) {
            return Result.BAD_SIGNATURE;
        }
        long expires;
        int difficulty;
        try {
            expires = Long.parseLong(parts[0]);
            difficulty = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return Result.MALFORMED;
        }
        if (nowEpochSeconds > expires) {
            return Result.EXPIRED;
        }
        if (difficulty < requiredDifficulty) {
            return Result.TOO_EASY;
        }
        if (leadingZeroBits(Tokens.sha256((challenge + ":" + nonce).getBytes(StandardCharsets.UTF_8))) < difficulty) {
            return Result.INSUFFICIENT;
        }
        purge(nowEpochSeconds);
        if (used.putIfAbsent(challenge, expires) != null) {
            return Result.REUSED;
        }
        return Result.OK;
    }

    private void purge(long now) {
        if (used.size() < 1000) {
            return;
        }
        Iterator<Map.Entry<String, Long>> it = used.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue() < now) {
                it.remove();
            }
        }
    }

    static int leadingZeroBits(byte[] hash) {
        int bits = 0;
        for (byte b : hash) {
            int v = b & 0xFF;
            if (v == 0) {
                bits += 8;
                continue;
            }
            bits += Integer.numberOfLeadingZeros(v) - 24;
            break;
        }
        return bits;
    }

    /** Löst eine Aufgabe (für Tests und Werkzeuge). */
    public static String solve(String challenge) {
        int difficulty = Integer.parseInt(challenge.split("\\.")[1]);
        for (long n = 0; n < Long.MAX_VALUE; n++) {
            String nonce = Long.toString(n);
            if (leadingZeroBits(Tokens.sha256((challenge + ":" + nonce).getBytes(StandardCharsets.UTF_8))) >= difficulty) {
                return nonce;
            }
        }
        throw new IllegalStateException();
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            byte[] sig = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(sig).substring(0, 22);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
