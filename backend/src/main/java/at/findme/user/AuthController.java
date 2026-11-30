package at.findme.user;

import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import at.findme.common.error.ApiException;
import at.findme.common.security.AppUserPrincipal;
import at.findme.common.security.SessionService;
import at.findme.common.web.ClientInfo;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentifizierung")
public class AuthController {

    public record RegisterRequest(@NotBlank @Email @Size(max = 320) String email,
                                  @NotBlank @Size(max = 200) String password,
                                  @Size(max = 5) String language,
                                  @AssertTrue(message = "Die Datenschutzerklärung muss akzeptiert werden") boolean acceptPrivacy) {
    }

    public record LoginRequest(@NotBlank @Size(max = 320) String email, @NotBlank @Size(max = 200) String password) {
    }

    public record CodeRequest(@NotBlank @Size(max = 20) String code) {
    }

    public record EmailRequest(@NotBlank @Email @Size(max = 320) String email) {
    }

    public record TokenRequest(@NotBlank @Size(max = 100) String token) {
    }

    public record ResetRequest(@NotBlank @Size(max = 100) String token, @NotBlank @Size(max = 200) String password) {
    }

    public record SessionInfo(boolean authenticated, Long id, String email, Set<String> roles, boolean mfaVerified,
                              boolean adminMfaRequired, String language) {
        static SessionInfo anonymous() {
            return new SessionInfo(false, null, null, Set.of(), false, false, null);
        }

        static SessionInfo of(AppUserPrincipal p) {
            return new SessionInfo(true, p.getId(), p.getEmail(), p.getRoles(), p.isMfaVerified(),
                    p.isAdminMfaPending(), p.getLanguage());
        }
    }

    public record LoginResponse(boolean mfaRequired, SessionInfo session) {
    }

    private final AuthService auth;
    private final SessionService sessions;
    private final ClientInfo clientInfo;

    public AuthController(AuthService auth, SessionService sessions, ClientInfo clientInfo) {
        this.auth = auth;
        this.sessions = sessions;
        this.clientInfo = clientInfo;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> register(@Valid @RequestBody RegisterRequest req) {
        auth.register(req.email(), req.password(), req.language());
        return Map.of("status", "VERIFICATION_SENT");
    }

    @PostMapping("/verify-email")
    public Map<String, String> verify(@Valid @RequestBody TokenRequest req) {
        auth.verifyEmail(req.token());
        return Map.of("status", "VERIFIED");
    }

    @PostMapping("/resend-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void resend(@Valid @RequestBody EmailRequest req) {
        auth.resendVerification(req.email());
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest request,
                               HttpServletResponse response) {
        AuthService.LoginResult result = auth.login(req.email(), req.password(), clientInfo.ipHash(request), request, response);
        return new LoginResponse(result.mfaRequired(), result.principal() == null ? null : SessionInfo.of(result.principal()));
    }

    @PostMapping("/login/2fa")
    public LoginResponse loginSecondFactor(@Valid @RequestBody CodeRequest req, HttpServletRequest request,
                                           HttpServletResponse response) {
        AppUserPrincipal p = auth.loginSecondFactor(req.code(), clientInfo.ipHash(request), request, response);
        return new LoginResponse(false, SessionInfo.of(p));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {
        sessions.logout(request);
    }

    @GetMapping("/session")
    public SessionInfo session(Authentication authentication, CsrfToken csrf) {
        // CsrfToken als Parameter stellt sicher, dass das XSRF-TOKEN-Cookie gesetzt wird.
        if (csrf != null) {
            csrf.getToken();
        }
        if (authentication != null && authentication.getPrincipal() instanceof AppUserPrincipal p) {
            return SessionInfo.of(p);
        }
        return SessionInfo.anonymous();
    }

    @PostMapping("/password/forgot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void forgot(@Valid @RequestBody EmailRequest req) {
        auth.forgotPassword(req.email());
    }

    @PostMapping("/password/reset")
    public Map<String, String> reset(@Valid @RequestBody ResetRequest req) {
        if (req.password() == null) {
            throw ApiException.badRequest("WEAK_PASSWORD", "Passwort fehlt");
        }
        auth.resetPassword(req.token(), req.password());
        return Map.of("status", "PASSWORD_CHANGED");
    }
}
