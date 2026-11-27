package at.findme.common.security;

import java.io.IOException;
import java.util.Set;

import org.springframework.web.filter.OncePerRequestFilter;

import at.findme.common.settings.SettingsService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Wartungsmodus: Lesende Zugriffe bleiben möglich, schreibende Zugriffe werden – außer für die
 * Administration und die Anmeldung – mit 503 abgewiesen.
 */
public class MaintenanceFilter extends OncePerRequestFilter {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private static final Set<String> ALWAYS_ALLOWED = Set.of(
            "/api/auth/login", "/api/auth/login/2fa", "/api/auth/logout", "/api/auth/session");

    private final SettingsService settings;

    public MaintenanceFilter(SettingsService settings) {
        this.settings = settings;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return !uri.startsWith("/api/") || uri.startsWith("/api/admin/") || ALWAYS_ALLOWED.contains(uri)
                || SAFE_METHODS.contains(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (settings.maintenanceMode()) {
            response.setHeader("Retry-After", "600");
            JsonResponses.problem(response, 503, "MAINTENANCE",
                    settings.getString("system.maintenanceMessage", "Wartungsarbeiten"));
            return;
        }
        chain.doFilter(request, response);
    }
}
