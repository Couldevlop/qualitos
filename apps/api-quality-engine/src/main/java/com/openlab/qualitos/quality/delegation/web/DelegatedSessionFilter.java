package com.openlab.qualitos.quality.delegation.web;

import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.delegation.application.DelegatedRequestService;
import com.openlab.qualitos.quality.delegation.application.DelegationPorts.RequestFacts;
import com.openlab.qualitos.quality.delegation.domain.DelegatedPrincipal;
import com.openlab.qualitos.quality.delegation.domain.DelegatedRequestPolicy;
import com.openlab.qualitos.quality.delegation.domain.DelegationRefusedException;
import com.openlab.qualitos.quality.delegation.domain.DelegationUnavailableException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * La porte unique des requêtes déléguées sur le moteur (ADR 0158).
 *
 * <p>Posé APRÈS l'authentification du jeton Keycloak. Pour une requête qui
 * présente un jeton de délégation :
 * <ol>
 *   <li>refuse si le jeton Keycloak porte déjà un client (un membre ne délègue pas) ;</li>
 *   <li>fait revérifier la requête par {@code api-core}, sans cache — {@code 503}
 *       si {@code api-core} ne répond pas, {@code 403} avec la raison sinon ;</li>
 *   <li>pose le client de la session et SUBSTITUE aux autorités du jeton le seul
 *       rôle de la portée ;</li>
 *   <li>après la requête, quel qu'en soit le sort, écrit l'événement dans la
 *       piste d'audit du client.</li>
 * </ol>
 * Toute requête déléguée passe par ici, lectures comprises : c'est ce qui rend
 * « chaque action est journalisée » vrai par construction.
 *
 * <p>{@code TenantJwtFilter}, posé avant, nettoie le contexte du client à la sortie.
 */
public class DelegatedSessionFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(DelegatedSessionFilter.class);

    public static final String DELEGATION_HEADER = "X-Qualitos-Delegation";

    /** Posé sur une requête déléguée admise : lu par {@link #closedSurfaces()}. */
    public static final String DELEGATED_ATTRIBUTE = DelegatedSessionFilter.class.getName() + ".DELEGATED";

    /**
     * Les surfaces fermées, vues par la chaîne d'autorisation de Spring : sur le
     * MÊME chemin que celui que route le DispatcherServlet, et non sur l'URI
     * brute. C'est la barrière principale ; la politique du filtre en est la
     * seconde. Ne correspond qu'aux requêtes déléguées : les membres du client
     * gardent leurs propres règles sur ces chemins.
     */
    public static RequestMatcher closedSurfaces() {
        List<RequestMatcher> chemins = new ArrayList<>();
        for (String prefixe : DelegatedRequestPolicy.CLOSED_PREFIXES) {
            chemins.add(PathPatternRequestMatcher.withDefaults().matcher(prefixe));
            chemins.add(PathPatternRequestMatcher.withDefaults().matcher(prefixe + "/**"));
        }
        RequestMatcher fermes = new OrRequestMatcher(chemins);
        return request -> Boolean.TRUE.equals(request.getAttribute(DELEGATED_ATTRIBUTE)) && fermes.matches(request);
    }

    private final ObjectProvider<DelegatedRequestService> service;

    public DelegatedSessionFilter(ObjectProvider<DelegatedRequestService> service) {
        this.service = service;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String token = request.getHeader(DELEGATION_HEADER);
        if (!StringUtils.hasText(token)) {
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
            refuse(response, HttpStatus.FORBIDDEN, "Un membre d'un client ne présente pas de jeton de délégation.");
            return;
        }
        DelegatedRequestService delegation = service.getIfAvailable();
        if (delegation == null) {
            refuse(response, HttpStatus.SERVICE_UNAVAILABLE, "La délégation n'est pas disponible.");
            return;
        }
        RequestFacts faits = new RequestFacts(request.getMethod(),
                request.getRequestURI().substring(request.getContextPath().length()),
                request.getRemoteAddr(), request.getHeader("User-Agent"));
        DelegatedPrincipal principal;
        try {
            principal = delegation.admit(subject(jwt), jwt.getTokenValue(), token.strip(), faits);
        } catch (DelegationRefusedException e) {
            refuse(response, HttpStatus.FORBIDDEN, e.getMessage());
            return;
        } catch (DelegationUnavailableException e) {
            log.warn("delegation.introspection.unavailable path={} error={}", faits.path(), e.getMessage());
            refuse(response, HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
            return;
        }

        request.setAttribute(DELEGATED_ATTRIBUTE, Boolean.TRUE);
        TenantContext.setTenantId(principal.tenantId().toString());
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
                principal.authorities().stream().map(SimpleGrantedAuthority::new).toList(),
                jwtAuth.getName()));
        int statut = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
        try {
            chain.doFilter(request, response);
            statut = response.getStatus();
        } finally {
            try {
                delegation.served(principal, faits, statut);
            } catch (RuntimeException e) {
                // La requête a déjà eu lieu : on ne peut plus la défaire. On le
                // crie, pour qu'une piste incomplète ne passe pas inaperçue.
                log.error("delegation.audit.failed session_id={} tenant_id={} path={} error={}",
                        principal.sessionId(), principal.tenantId(), faits.path(), e.getClass().getSimpleName());
            }
        }
    }

    private static UUID subject(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            return null;
        }
    }

    private static void refuse(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"type\":\"https://qualitos.io/errors/delegation-refused\","
                + "\"title\":\"Delegation Refused\",\"status\":" + status.value()
                + ",\"detail\":\"" + escape(detail) + "\"}");
    }

    static String escape(String s) {
        if (s == null) {
            return "";
        }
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
