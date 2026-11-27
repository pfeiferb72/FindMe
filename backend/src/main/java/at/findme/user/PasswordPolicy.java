package at.findme.user;

import java.util.Locale;
import java.util.Set;

import at.findme.common.error.ApiException;

/** Mindestanforderungen an Passwörter. */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 10;
    public static final int MAX_LENGTH = 200;

    private static final Set<String> COMMON = Set.of(
            "passwort123", "password123", "1234567890", "qwertzuiop", "qwertyuiop", "findme1234", "letmein123",
            "passwort1234", "password1234", "hallo12345", "123456789a", "abcdefghij");

    private PasswordPolicy() {
    }

    public static void check(String password, String email) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw ApiException.badRequest("WEAK_PASSWORD", "Das Passwort muss mindestens " + MIN_LENGTH + " Zeichen lang sein");
        }
        if (password.length() > MAX_LENGTH) {
            throw ApiException.badRequest("WEAK_PASSWORD", "Das Passwort ist zu lang");
        }
        boolean letter = password.chars().anyMatch(Character::isLetter);
        boolean other = password.chars().anyMatch(c -> !Character.isLetter(c));
        if (!letter || !other) {
            throw ApiException.badRequest("WEAK_PASSWORD", "Das Passwort muss Buchstaben und Ziffern oder Sonderzeichen enthalten");
        }
        String lower = password.toLowerCase(Locale.ROOT);
        if (COMMON.contains(lower)) {
            throw ApiException.badRequest("WEAK_PASSWORD", "Dieses Passwort ist zu häufig verwendet");
        }
        if (email != null) {
            String local = email.toLowerCase(Locale.ROOT).split("@")[0];
            if (local.length() >= 4 && lower.contains(local)) {
                throw ApiException.badRequest("WEAK_PASSWORD", "Das Passwort darf die E-Mail-Adresse nicht enthalten");
            }
        }
    }

    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
