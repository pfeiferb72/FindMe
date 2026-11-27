package at.findme.common.security;

import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.web.filter.OncePerRequestFilter;

import at.findme.common.ratelimit.RateLimiter;
import at.findme.common.web.ClientInfo;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Rate Limiting für öffentliche und authentifizierungsbezogene Schnittstellen (SEC04, SEC08). */
public class RateLimitFilter extends OncePerRequestFilter {

    /** Eine Regel: Methode, Pfadmuster, Burst-Kapazität und Nachfüllrate pro Minute. */
    record Rule(String name, String method, Pattern path, int capacity, double perMinute) {
        boolean matches(HttpServletRequest r) {
            return (method == null || method.equalsIgnoreCase(r.getMethod())) && path.matcher(r.getRequestURI()).matches();
        }
    }

    static final List<Rule> RULES = List.of(
            new Rule("login", "POST", Pattern.compile("/api/auth/login(/2fa)?"), 10, 10),
            new Rule("account-mail", "POST",
                    Pattern.compile("/api/auth/(register|resend-verification|password/forgot)"), 5, 5.0 / 60),
            new Rule("password-reset", "POST", Pattern.compile("/api/auth/password/reset"), 5, 5.0 / 60),
            new Rule("contact", "POST", Pattern.compile("/api/public/f/[^/]+/contact"), 5, 10.0 / 60),
            new Rule("finder-write", "POST", Pattern.compile("/api/public/conversations/[^/]+/.*"), 30, 30),
            new Rule("finder-recover", "POST", Pattern.compile("/api/public/finder-recover"), 3, 3.0 / 60),
            new Rule("public-report", "POST", Pattern.compile("/api/public/reports"), 5, 5.0 / 60),
            new Rule("activation", "POST", Pattern.compile("/api/qr/activate"), 10, 10.0 / 60),
            new Rule("scan", "GET", Pattern.compile("/api/public/f/[^/]+"), 60, 60),
            new Rule("public", null, Pattern.compile("/api/public/.*"), 120, 120));

    private final RateLimiter limiter;
    private final ClientInfo clientInfo;
    private final boolean enabled;

    public RateLimitFilter(RateLimiter limiter, ClientInfo clientInfo, boolean enabled) {
        this.limiter = limiter;
        this.clientInfo = clientInfo;
        this.enabled = enabled;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled || !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        for (Rule rule : RULES) {
            if (rule.matches(request)) {
                String key = rule.name() + ":" + clientInfo.ipHash(request);
                if (!limiter.tryAcquire(key, rule.capacity(), rule.perMinute(), System.nanoTime())) {
                    response.setHeader("Retry-After", String.valueOf((int) Math.ceil(60.0 / rule.perMinute())));
                    JsonResponses.problem(response, 429, "RATE_LIMITED",
                            "Zu viele Anfragen. Bitte versuche es später erneut.");
                    return;
                }
                break;
            }
        }
        chain.doFilter(request, response);
    }
}
