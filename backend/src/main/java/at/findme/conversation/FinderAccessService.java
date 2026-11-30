package at.findme.conversation;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.config.AppProperties;
import at.findme.common.crypto.Tokens;
import at.findme.common.error.ApiException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Sicherer Wiederaufruf durch nicht registrierte Finder (Kap. 5.6, E14, SEC15, SEC17).
 *
 * <p>Nach der ersten Nachricht erhält der Finder ein 256-Bit-Zugangstoken. Es wird
 * <ul>
 *   <li>als HttpOnly-Cookie gesetzt, das nur für die Pfade dieser Konversation gilt (Wiedererkennung im Browser),</li>
 *   <li>als persönlicher Link {@code /c/<id>#<token>} angezeigt (Fragment wird nie an Server übertragen),</li>
 *   <li>optional per E-Mail zugestellt.</li>
 * </ul>
 * Gespeichert wird ausschließlich der SHA-256-Hash. Das bloße Scannen des QR-Codes gewährt
 * keinerlei Zugriff auf bestehende Konversationen.</p>
 */
@Service
public class FinderAccessService {

    public static final String HEADER = "X-Finder-Token";
    public static final String COOKIE_PREFIX = "FMF_";

    private final FinderAccessTokenRepository tokens;
    private final ConversationRepository conversations;
    private final AppProperties props;

    public FinderAccessService(FinderAccessTokenRepository tokens, ConversationRepository conversations,
                               AppProperties props) {
        this.tokens = tokens;
        this.conversations = conversations;
        this.props = props;
    }

    private Duration validity() {
        int days = props.security() == null || props.security().finderTokenDays() <= 0 ? 365
                : props.security().finderTokenDays();
        return Duration.ofDays(days);
    }

    @Transactional
    public String issue(Conversation c) {
        String raw = Tokens.secretToken();
        tokens.save(new FinderAccessToken(c.getId(), Tokens.sha256Hex(raw), Instant.now().plus(validity())));
        return raw;
    }

    /** Liefert die Konversation, wenn das mitgesendete Token gültig ist – sonst einheitlich 403. */
    @Transactional
    public Conversation authenticate(String publicId, HttpServletRequest request) {
        return authenticateToken(publicId, tokenFrom(publicId, request));
    }

    @Transactional
    public Conversation authenticateToken(String publicId, String raw) {
        if (!Tokens.isWellFormed(publicId, 10, 32) || !Tokens.isWellFormed(raw, 30, 64)) {
            throw denied();
        }
        FinderAccessToken t = tokens.findByTokenHash(Tokens.sha256Hex(raw)).orElseThrow(FinderAccessService::denied);
        Instant now = Instant.now();
        if (!t.isValid(now)) {
            throw denied();
        }
        Conversation c = conversations.findById(t.getConversationId()).orElseThrow(FinderAccessService::denied);
        if (!c.getPublicId().equals(publicId)) {
            throw denied();
        }
        if (t.getLastUsedAt() == null || t.getLastUsedAt().isBefore(now.minus(5, ChronoUnit.MINUTES))) {
            t.setLastUsedAt(now);
        }
        return c;
    }

    /** Widerruft das aktuell verwendete Token („Zugang auf diesem Gerät entfernen“). */
    @Transactional
    public void revoke(String publicId, HttpServletRequest request) {
        String raw = tokenFrom(publicId, request);
        if (raw != null) {
            tokens.findByTokenHash(Tokens.sha256Hex(raw)).ifPresent(t -> t.setRevokedAt(Instant.now()));
        }
    }

    /** Widerruft alle Token und stellt ein neues aus (Wiederherstellung per E-Mail). */
    @Transactional
    public String rotate(Conversation c) {
        tokens.revokeAll(c.getId(), Instant.now());
        return issue(c);
    }

    public String resumeLink(Conversation c, String raw) {
        return props.baseUrl() + "/c/" + c.getPublicId() + "#" + raw;
    }

    public void setCookie(HttpServletResponse response, String publicId, String raw) {
        ResponseCookie cookie = ResponseCookie.from(COOKIE_PREFIX + publicId, raw)
                .httpOnly(true)
                .secure(props.cookieSecure())
                .sameSite("Strict")
                .path("/api/public/conversations/" + publicId)
                .maxAge(validity())
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public void clearCookie(HttpServletResponse response, String publicId) {
        ResponseCookie cookie = ResponseCookie.from(COOKIE_PREFIX + publicId, "")
                .httpOnly(true)
                .secure(props.cookieSecure())
                .sameSite("Strict")
                .path("/api/public/conversations/" + publicId)
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    static String tokenFrom(String publicId, HttpServletRequest request) {
        String header = request.getHeader(HEADER);
        if (header != null && !header.isBlank()) {
            return header.trim();
        }
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie c : cookies) {
                if ((COOKIE_PREFIX + publicId).equals(c.getName())) {
                    return c.getValue();
                }
            }
        }
        return null;
    }

    static ApiException denied() {
        return ApiException.forbidden("FINDER_ACCESS_DENIED",
                "Kein Zugriff. Bitte nutze deinen persönlichen Link oder stelle den Zugang per E-Mail wieder her.");
    }

    public Optional<Conversation> byPublicId(String publicId) {
        return conversations.findByPublicId(publicId);
    }
}
