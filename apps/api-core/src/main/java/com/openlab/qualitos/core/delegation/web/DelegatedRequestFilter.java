package com.openlab.qualitos.core.delegation.web;

import com.openlab.qualitos.core.delegation.application.DelegationService;
import com.openlab.qualitos.core.delegation.application.DelegationViews.ResolvedDelegation;
import com.openlab.qualitos.core.delegation.domain.DelegationRefusedException;
import com.openlab.qualitos.core.delegation.domain.DelegationUnavailableException;
import com.openlab.qualitos.core.security.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Les requêtes déléguées qui arrivent sur {@code api-core} (ADR 0158 §5).
 *
 * <p>{@code api-core} porte l'administration du client : comptes, rôles,
 * accords des cabinets, messagerie, facturation. Un délégué n'a rien à y
 * faire. Une requête qui présente un jeton de délégation n'y ouvre donc que
 * deux choses :
 * <ul>
 *   <li>la console du consultant ({@code /api/v1/partner/**}) et
 *       l'introspection ({@code /api/v1/delegation/**}), qui lisent le jeton
 *       elles-mêmes : le filtre les laisse passer telles quelles ;</li>
 *   <li>la <b>lecture</b> de l'annuaire du client ({@code GET /api/v1/directory/**}),
 *       sans laquelle un délégué ne peut désigner personne : le client, le rôle
 *       et l'acteur réel sont alors posés, après revérification complète.</li>
 * </ul>
 * Tout le reste est refusé en {@code 403}, quels que soient les droits.
 *
 * <p>Posé APRÈS l'authentification du jeton Keycloak : il lit son {@code sub}
 * validé. {@code TenantJwtFilter}, posé avant, nettoie le contexte à la sortie.
 */
public class DelegatedRequestFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(DelegatedRequestFilter.class);

    static final String DELEGATED_AUTHORITY = "ROLE_DELEGATED_SESSION";

    /** Posé sur une requête déléguée admise : lu par {@link #outsideDelegatedSurface()}. */
    public static final String DELEGATED_ATTRIBUTE = DelegatedRequestFilter.class.getName() + ".DELEGATED";

    /**
     * Toute requête déléguée admise qui n'est pas une lecture de l'annuaire, vue
     * par la chaîne d'autorisation de Spring : sur le MÊME chemin que celui que
     * route le DispatcherServlet, et non sur l'URI brute. C'est la barrière
     * principale ; le contrôle du filtre en est la seconde.
     */
    public static RequestMatcher outsideDelegatedSurface() {
        RequestMatcher annuaire = new OrRequestMatcher(
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/v1/directory"),
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/api/v1/directory/**"),
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.HEAD, "/api/v1/directory"),
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.HEAD, "/api/v1/directory/**"));
        return request -> Boolean.TRUE.equals(request.getAttribute(DELEGATED_ATTRIBUTE)) && !annuaire.matches(request);
    }

    /**
     * Vrai si le chemin BRUT n'est pas sous sa forme canonique : encodage,
     * paramètre de chemin ({@code ;}), barre doublée, oblique inverse, segment
     * {@code .} ou {@code ..}. C'est la forme qu'on prendrait pour faire passer
     * une requête pour une autre aux yeux d'un contrôle par préfixe : une
     * requête déléguée ainsi écrite est refusée plutôt que normalisée.
     */
    static boolean isNonCanonical(String rawPath) {
        if (rawPath == null || rawPath.isEmpty()) {
            return false;
        }
        return rawPath.indexOf('%') >= 0 || rawPath.indexOf(';') >= 0 || rawPath.indexOf('\\') >= 0
                || rawPath.contains("//") || rawPath.contains("/./") || rawPath.contains("/../")
                || rawPath.endsWith("/.") || rawPath.endsWith("/..");
    }

    private final ObjectProvider<DelegationService> service;

    public DelegatedRequestFilter(ObjectProvider<DelegationService> service) {
        this.service = service;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String token = request.getHeader(DelegationHeaders.DELEGATION);
        if (!StringUtils.hasText(token)) {
            chain.doFilter(request, response);
            return;
        }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (isNonCanonical(path)) {
            refuse(response, HttpStatus.FORBIDDEN, "Adresse non canonique : refusée en session déléguée.");
            return;
        }
        if (path.startsWith("/api/v1/partner/") || path.startsWith("/api/v1/delegation/")) {
            chain.doFilter(request, response);
            return;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth instanceof JwtAuthenticationToken jwtAuth) || !auth.isAuthenticated()) {
            // Pas de jeton Keycloak valide : la chaîne répondra 401.
            chain.doFilter(request, response);
            return;
        }
        Jwt jwt = jwtAuth.getToken();
        if (StringUtils.hasText(jwt.getClaimAsString("tenant_id"))) {
            refuse(response, HttpStatus.FORBIDDEN,
                    "Un membre d'un client ne présente pas de jeton de délégation.");
            return;
        }
        if (!isDirectoryRead(request.getMethod(), path)) {
            refuse(response, HttpStatus.FORBIDDEN,
                    "Cette fonction n'est pas ouverte en session déléguée.");
            return;
        }
        DelegationService delegation = service.getIfAvailable();
        if (delegation == null) {
            refuse(response, HttpStatus.SERVICE_UNAVAILABLE, "La délégation n'est pas disponible.");
            return;
        }
        ResolvedDelegation resolved;
        try {
            resolved = delegation.resolve(subject(jwt), token, false);
        } catch (DelegationRefusedException e) {
            refuse(response, HttpStatus.FORBIDDEN, e.getMessage());
            return;
        } catch (DelegationUnavailableException e) {
            refuse(response, HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
            return;
        }
        request.setAttribute(DELEGATED_ATTRIBUTE, Boolean.TRUE);
        TenantContext.setTenantId(resolved.tenantId().toString());
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of(
                new SimpleGrantedAuthority("ROLE_" + resolved.businessRole().toUpperCase(Locale.ROOT)),
                new SimpleGrantedAuthority(DELEGATED_AUTHORITY)), jwtAuth.getName()));
        log.info("partner.access.used session_id={} account_id={} firm_id={} tenant_id={} method={} path={}",
                resolved.sessionId(), resolved.accountId(), resolved.firmId(), resolved.tenantId(),
                request.getMethod(), path);
        chain.doFilter(request, response);
    }

    private static boolean isDirectoryRead(String method, String path) {
        boolean lecture = "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method);
        return lecture && (path.equals("/api/v1/directory") || path.startsWith("/api/v1/directory/"));
    }

    private static UUID subject(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            return null;
        }
    }

    private static void refuse(HttpServletResponse response, HttpStatus status, String detail)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"type\":\"https://qualitos.io/errors/delegation-refused\","
                + "\"title\":\"Delegation Refused\",\"status\":" + status.value()
                + ",\"detail\":\"" + escape(detail) + "\"}");
    }

    static String escape(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }
}
