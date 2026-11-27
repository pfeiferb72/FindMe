package at.findme.common.crypto;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class CryptoTest {

    @Test
    void qrTokensHave128BitsAndAreUnique() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 5000; i++) {
            String t = Tokens.qrToken();
            assertEquals(22, t.length(), "128 Bit in Base62 = 22 Zeichen");
            assertTrue(Tokens.isWellFormed(t, 22, 22));
            assertTrue(seen.add(t));
        }
        assertEquals(43, Tokens.secretToken().length());
    }

    @Test
    void wellFormedRejectsInjection() {
        assertFalse(Tokens.isWellFormed("abc'; drop table", 1, 40));
        assertFalse(Tokens.isWellFormed("", 1, 40));
        assertFalse(Tokens.isWellFormed(null, 1, 40));
    }

    @Test
    void sha256HexKnownValue() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Tokens.sha256Hex("abc"));
    }

    @Test
    void activationKeyFormatAndNormalisation() {
        String key = Tokens.activationKey();
        assertTrue(key.matches("[2-9A-HJ-NP-Z]{4}-[2-9A-HJ-NP-Z]{4}-[2-9A-HJ-NP-Z]{4}"), key);
        assertEquals(key.replace("-", ""), Tokens.normalizeActivationKey(" " + key.toLowerCase() + " "));
    }

    @Test
    void base32RoundTripAndRfcVector() {
        assertEquals("MZXW6YTBOI", Base32.encode("foobar".getBytes(StandardCharsets.US_ASCII)));
        byte[] random = Tokens.randomBytes(20);
        assertArrayEquals(random, Base32.decode(Base32.encode(random)));
        assertThrows(IllegalArgumentException.class, () -> Base32.decode("0189"));
    }

    @Test
    void totpMatchesRfc6238Vectors() {
        byte[] secret = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
        // RFC 6238 Anhang B (8 Stellen) – hier die letzten 6 Stellen
        assertEquals("287082", Totp.code(secret, Totp.counterAt(59)));
        assertEquals("081804", Totp.code(secret, Totp.counterAt(1111111109L)));
        assertEquals("005924", Totp.code(secret, Totp.counterAt(1234567890L)));
    }

    @Test
    void totpVerifyWindow() {
        byte[] secret = Totp.newSecret();
        long now = 1_800_000_000L;
        String current = Totp.code(secret, Totp.counterAt(now));
        String previous = Totp.code(secret, Totp.counterAt(now - 30));
        String old = Totp.code(secret, Totp.counterAt(now - 120));
        assertTrue(Totp.verify(secret, current, now, 1) >= 0);
        assertTrue(Totp.verify(secret, previous, now, 1) >= 0);
        assertEquals(-1, Totp.verify(secret, old, now, 1));
        assertEquals(-1, Totp.verify(secret, "12ab56", now, 1));
        assertTrue(Totp.otpauthUri("FindMe", "a@b.at", "ABC").startsWith("otpauth://totp/FindMe:a%40b.at?secret=ABC"));
    }

    @Test
    void secretCipherRoundTripAndTamperDetection() {
        SecretCipher cipher = new SecretCipher(Tokens.randomBytes(32));
        byte[] plain = "geheim".getBytes(StandardCharsets.UTF_8);
        String enc1 = cipher.encrypt(plain);
        String enc2 = cipher.encrypt(plain);
        assertNotEquals(enc1, enc2, "zufälliger IV");
        assertArrayEquals(plain, cipher.decrypt(enc1));
        String tampered = enc1.substring(0, enc1.length() - 3) + (enc1.endsWith("A") ? "BBB" : "AAA");
        assertThrows(IllegalStateException.class, () -> cipher.decrypt(tampered));
        assertThrows(IllegalArgumentException.class, () -> new SecretCipher(new byte[16]));
    }

    @Test
    void proofOfWorkLifecycle() {
        ProofOfWork pow = new ProofOfWork(Tokens.randomBytes(32));
        long now = 1_800_000_000L;
        String challenge = pow.issue(10, now);
        String nonce = ProofOfWork.solve(challenge);
        assertEquals(ProofOfWork.Result.OK, pow.verify(challenge, nonce, 10, now + 5));
        assertEquals(ProofOfWork.Result.REUSED, pow.verify(challenge, nonce, 10, now + 6));

        String c2 = pow.issue(10, now);
        assertEquals(ProofOfWork.Result.EXPIRED, pow.verify(c2, ProofOfWork.solve(c2), 10, now + ProofOfWork.VALIDITY_SECONDS + 1));
        String c3 = pow.issue(4, now);
        assertEquals(ProofOfWork.Result.TOO_EASY, pow.verify(c3, ProofOfWork.solve(c3), 10, now));
        String c4 = pow.issue(10, now);
        String forged = c4.substring(0, c4.lastIndexOf('.') + 1) + "AAAAAAAAAAAAAAAAAAAAAA";
        assertEquals(ProofOfWork.Result.BAD_SIGNATURE, pow.verify(forged, "1", 10, now));
        assertEquals(ProofOfWork.Result.MALFORMED, pow.verify("x", "1", 10, now));
    }

    @Test
    void leadingZeroBits() {
        assertEquals(8, ProofOfWork.leadingZeroBits(new byte[] {0, (byte) 0x80}));
        assertEquals(12, ProofOfWork.leadingZeroBits(new byte[] {0, 0x0F}));
        assertEquals(0, ProofOfWork.leadingZeroBits(new byte[] {(byte) 0xFF}));
    }
}
