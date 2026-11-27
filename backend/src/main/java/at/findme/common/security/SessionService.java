package at.findme.common.security;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;

import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/** Anlegen und Beenden von Benutzersitzungen. */
@Service
public class SessionService {

    public static final String PENDING_MFA_USER = "findme.pendingMfaUser";
    public static final String PENDING_MFA_SINCE = "findme.pendingMfaSince";

    private final SecurityContextRepository contextRepository;
    private final ObjectProvider<FindByIndexNameSessionRepository<? extends Session>> sessionsProvider;

    public SessionService(SecurityContextRepository contextRepository,
                          ObjectProvider<FindByIndexNameSessionRepository<? extends Session>> sessionsProvider) {
        this.contextRepository = contextRepository;
        this.sessionsProvider = sessionsProvider;
    }

    private Map<String, ? extends Session> sessionsOf(long userId) {
        FindByIndexNameSessionRepository<? extends Session> repo = sessionsProvider.getIfAvailable();
        return repo == null ? Map.of() : repo.findByPrincipalName(String.valueOf(userId));
    }

    private void delete(String sessionId) {
        FindByIndexNameSessionRepository<? extends Session> repo = sessionsProvider.getIfAvailable();
        if (repo != null) {
            repo.deleteById(sessionId);
        }
    }

    /** Meldet den Benutzer an und wechselt dabei die Sitzungs-ID (Schutz gegen Session Fixation). */
    public void establish(AppUserPrincipal principal, HttpServletRequest request, HttpServletResponse response) {
        HttpSession existing = request.getSession(false);
        if (existing != null) {
            existing.removeAttribute(PENDING_MFA_USER);
            existing.removeAttribute(PENDING_MFA_SINCE);
            request.changeSessionId();
        } else {
            request.getSession(true);
        }
        UsernamePasswordAuthenticationToken auth =
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.authorities());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
    }

    public void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
    }

    /** Beendet alle Sitzungen eines Benutzers außer der aktuellen (z. B. nach Passwortänderung). */
    public int invalidateOthers(long userId, HttpServletRequest request) {
        HttpSession current = request.getSession(false);
        String currentId = current == null ? null : current.getId();
        List<String> ids = new ArrayList<>(sessionsOf(userId).keySet());
        int n = 0;
        for (String id : ids) {
            if (!id.equals(currentId)) {
                delete(id);
                n++;
            }
        }
        return n;
    }

    /** Beendet alle Sitzungen eines Benutzers, z. B. nach Sperrung oder Passwortänderung. */
    public int invalidateAll(long userId) {
        List<String> ids = new ArrayList<>(sessionsOf(userId).keySet());
        for (String id : ids) {
            delete(id);
        }
        return ids.size();
    }
}
