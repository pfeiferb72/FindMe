package at.findme.common.security;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Angemeldeter Benutzer in der Sitzung. Enthält bewusst keine Passwort-Hashes oder
 * Geheimnisse, da die Sitzung serialisiert in der Datenbank liegt.
 */
public final class AppUserPrincipal implements AuthenticatedPrincipal, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final long id;
    private final String email;
    private final Set<String> roles;
    private final boolean mfaVerified;
    private final String language;

    public AppUserPrincipal(long id, String email, Set<String> roles, boolean mfaVerified, String language) {
        this.id = id;
        this.email = email;
        this.roles = Collections.unmodifiableSet(new LinkedHashSet<>(roles));
        this.mfaVerified = mfaVerified;
        this.language = language;
    }

    /** Für Spring Session: der Principal-Name ist die stabile Benutzer-ID (nicht die änderbare E-Mail). */
    @Override
    public String getName() {
        return String.valueOf(id);
    }

    public long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public Set<String> getRoles() {
        return roles;
    }

    public boolean isMfaVerified() {
        return mfaVerified;
    }

    public String getLanguage() {
        return language;
    }

    public boolean hasPrivilegedRole() {
        return roles.contains("ADMIN") || roles.contains("MODERATOR");
    }

    /** Privilegierte Rollen werden nur nach erfolgter Zwei-Faktor-Anmeldung wirksam (SEC07). */
    public boolean isAdminMfaPending() {
        return hasPrivilegedRole() && !mfaVerified;
    }

    public List<GrantedAuthority> authorities() {
        List<GrantedAuthority> list = new ArrayList<>();
        list.add(new SimpleGrantedAuthority("ROLE_USER"));
        if (mfaVerified) {
            for (String r : roles) {
                if (!r.equals("USER")) {
                    list.add(new SimpleGrantedAuthority("ROLE_" + r));
                }
            }
        }
        return list;
    }

    public boolean effectiveRole(String role) {
        return role.equals("USER") || (mfaVerified && roles.contains(role));
    }
}
