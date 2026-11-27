package at.findme.publicpage;

import org.springframework.stereotype.Component;

import at.findme.common.crypto.ProofOfWork;
import at.findme.common.error.ApiException;
import at.findme.common.settings.SettingsService;

/** Spam- und Bot-Schutz öffentlicher Formulare: Honeypot-Feld und Proof-of-Work (SEC09). */
@Component
public class BotGuard {

    private final ProofOfWork pow;
    private final SettingsService settings;

    public BotGuard(ProofOfWork pow, SettingsService settings) {
        this.pow = pow;
        this.settings = settings;
    }

    public int difficulty() {
        return Math.max(0, Math.min(settings.getInt("security.powDifficulty", 14), 24));
    }

    public String issue() {
        return pow.issue(difficulty(), System.currentTimeMillis() / 1000);
    }

    public void check(String challenge, String nonce, String honeypot) {
        if (honeypot != null && !honeypot.isBlank()) {
            throw ApiException.badRequest("BOT_DETECTED", "Anfrage abgelehnt");
        }
        int d = difficulty();
        if (d == 0) {
            return;
        }
        ProofOfWork.Result r = pow.verify(challenge, nonce, d, System.currentTimeMillis() / 1000);
        if (r != ProofOfWork.Result.OK) {
            throw ApiException.badRequest("BOT_CHECK_FAILED", "Die Sicherheitsprüfung ist fehlgeschlagen. Bitte lade die Seite neu.");
        }
    }
}
