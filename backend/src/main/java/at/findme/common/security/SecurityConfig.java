package at.findme.common.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import at.findme.common.config.AppProperties;
import at.findme.common.ratelimit.RateLimiter;
import at.findme.common.settings.SettingsService;
import at.findme.common.web.ClientInfo;

/**
 * Zentrale Sicherheitskonfiguration.
 *
 * <ul>
 *   <li>Serverseitige Sitzungen (Spring Session JDBC), Cookie HttpOnly/Secure/SameSite=Lax.</li>
 *   <li>CSRF-Schutz für alle schreibenden Aufrufe, auch die öffentlichen Finder-Schnittstellen.</li>
 *   <li>Rollenbasierte Zugriffe; Administrationsrollen erst nach 2FA wirksam.</li>
 *   <li>Rate Limiting und Wartungsmodus als vorgeschaltete Filter.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityContextRepository contextRepository,
                                                   RateLimiter rateLimiter, ClientInfo clientInfo,
                                                   SettingsService settings, AppProperties props) throws Exception {
        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookieCustomizer(c -> c.secure(props.cookieSecure()).sameSite("Strict").path("/"));

        http
                .securityContext(sc -> sc.securityContextRepository(contextRepository))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepository)
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler()))
                .sessionManagement(s -> s
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation(f -> f.changeSessionId()))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/public/**", "/api/auth/**", "/api/categories", "/api/plans",
                                "/api/docs/**", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/admin/moderation/**").hasAnyRole("ADMIN", "MODERATOR")
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                JsonResponses.problem(res, 401, "UNAUTHENTICATED", "Anmeldung erforderlich"))
                        .accessDeniedHandler((req, res, ex) ->
                                JsonResponses.problem(res, 403, "ACCESS_DENIED", "Keine Berechtigung")))
                .headers(h -> h
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'none'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; "
                                        + "script-src 'self'; frame-ancestors 'none'"))
                        .frameOptions(f -> f.deny())
                        .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .formLogin(f -> f.disable())
                .httpBasic(b -> b.disable())
                .logout(l -> l.disable())
                .requestCache(rc -> rc.disable())
                .addFilterBefore(new RateLimitFilter(rateLimiter, clientInfo, !props.rateLimitDisabled()), CsrfFilter.class)
                .addFilterAfter(new MaintenanceFilter(settings), CsrfFilter.class);
        return http.build();
    }
}
