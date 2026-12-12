package com.openlab.qualitos.quality.externalaccess.web;

import com.openlab.qualitos.quality.externalaccess.domain.ExternalAccessDeadline;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Ferme l'accès d'un auditeur externe à son échéance (ADR 0159).
 *
 * <p>Posé APRÈS l'authentification du jeton : il lit les rôles du realm et la
 * revendication {@code access_until} du jeton validé. Sans état, comme la
 * lecture du client : un jeton émis avant l'échéance cesse de servir à
 * l'échéance, sans attendre sa propre expiration.
 *
 * <p>Ni composant ni bean : instancié par {@code SecurityConfig}.
 */
public class ExternalAccessDeadlineFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ExternalAccessDeadlineFilter.class);

    private final Clock clock;

    public ExternalAccessDeadlineFilter(Clock clock) {
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth && auth.isAuthenticated()) {
            Jwt jwt = jwtAuth.getToken();
            Optional<String> refus = ExternalAccessDeadline.refusal(realmRoles(jwt),
                    jwt.getClaimAsString(ExternalAccessDeadline.CLAIM), clock.instant());
            if (refus.isPresent()) {
                log.info("external-access.refused subject={} path={}", jwt.getSubject(), request.getRequestURI());
                response.setStatus(HttpStatus.FORBIDDEN.value());
                response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                response.getWriter().write("{\"type\":\"https://qualitos.io/errors/external-access-ended\","
                        + "\"title\":\"External Access Ended\",\"status\":403,\"detail\":\""
                        + refus.get().replace("\\", "\\\\").replace("\"", "\\\"") + "\"}");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    /** Les rôles du realm, tels que Keycloak les publie dans {@code realm_access.roles}. */
    static Collection<String> realmRoles(Jwt jwt) {
        Object acces = jwt.getClaims().get("realm_access");
        if (acces instanceof Map<?, ?> m && m.get("roles") instanceof Collection<?> roles) {
            return roles.stream().map(String::valueOf).toList();
        }
        return List.of();
    }
}
