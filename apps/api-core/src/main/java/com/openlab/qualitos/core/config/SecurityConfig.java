package com.openlab.qualitos.core.config;

import com.openlab.qualitos.core.delegation.application.DelegationService;
import com.openlab.qualitos.core.delegation.web.DelegatedRequestFilter;
import com.openlab.qualitos.core.externalaccess.web.ExternalAccessDeadlineFilter;
import com.openlab.qualitos.core.security.TenantJwtFilter;
import com.openlab.qualitos.core.user.MemberProvisioning;
import com.openlab.qualitos.core.user.MemberProvisioningFilter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.Ordered;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.time.Clock;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Configuration Spring Security.
 *
 * <ul>
 *   <li>API stateless — CSRF désactivé, sessions STATELESS.</li>
 *   <li>OAuth2 Resource Server avec JWT Keycloak.</li>
 *   <li>/api/v1/tenants réservé ROLE_SUPER_ADMIN.</li>
 *   <li>/api/v1/users réservé ROLE_ADMIN + ROLE_SUPER_ADMIN.</li>
 *   <li>/api/v1/directory : lecture seule pour tout utilisateur authentifié (ADR 0091).</li>
 *   <li>/actuator/health public.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * Déclare TenantJwtFilter comme bean Spring pour l'injection dans la chaîne de sécurité.
     * Ne pas annoter TenantJwtFilter lui-même avec @Component pour éviter la double-registration
     * automatique par Spring Boot (OncePerRequestFilter est détecté automatiquement).
     */
    @Bean
    public TenantJwtFilter tenantJwtFilter(JwtDecoder jwtDecoder) {
        return new TenantJwtFilter(jwtDecoder);
    }

    @Value("${qualitos.cors.allowed-origins:http://localhost:4200}")
    private String allowedOriginsCsv;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(Arrays.asList(allowedOriginsCsv.split(",")));
        cfg.setAllowedMethods(List.of("GET","POST","PUT","PATCH","DELETE","OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization","Content-Type","Accept","X-Requested-With","X-Tenant-Id","X-Correlation-Id",
                // Le jeton de délégation, à côté du jeton Keycloak (ADR 0158).
                "X-Qualitos-Delegation"));
        cfg.setExposedHeaders(List.of("Location","X-Correlation-Id"));
        cfg.setAllowCredentials(true);
        cfg.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        return source;
    }

    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilterRegistration(
            @org.springframework.beans.factory.annotation.Qualifier("corsConfigurationSource")
            CorsConfigurationSource source) {
        FilterRegistrationBean<CorsFilter> bean = new FilterRegistrationBean<>(new CorsFilter(source));
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return bean;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   TenantJwtFilter tenantJwtFilter,
                                                   @org.springframework.beans.factory.annotation.Qualifier("corsConfigurationSource")
                                                   CorsConfigurationSource corsSource,
                                                   ObjectProvider<MemberProvisioning> provisioning,
                                                   ObjectProvider<DelegationService> delegation,
                                                   ObjectProvider<Clock> clocks) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsSource))
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // CORS preflight: doit passer sans token.
                .requestMatchers(org.springframework.http.HttpMethod.OPTIONS, "/**").permitAll()
                // Session déléguée (ADR 0158) : hors de la lecture de l'annuaire,
                // rien, sur le chemin même que route le DispatcherServlet.
                .requestMatchers(DelegatedRequestFilter.outsideDelegatedSurface()).denyAll()
                // Endpoints publics
                // /actuator/health/** et non /actuator/health : les sondes Kubernetes interrogent
                //   les groupes /actuator/health/readiness et /actuator/health/liveness, qui
                //   sont des SOUS-CHEMINS. Avec le motif exact, elles recevaient 401 et le pod
                //   ne passait jamais Ready. Le groupe health reste limité aux endpoints exposés
                //   par management.endpoints (health, info, metrics, prometheus).
                .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                // OpenAPI / Swagger UI (dev)
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                // Gestion des tenants : Super Admin uniquement
                .requestMatchers("/api/v1/tenants/**").hasRole("SUPER_ADMIN")
                // Fin de contrat d'un client (ADR 0163) : l'éditeur seul. Hors de
                // /api/v1/tenants pour qu'un ingress dédié lui donne son propre
                // délai de lecture sans motif à joker.
                .requestMatchers("/api/v1/offboarding/**").hasRole("SUPER_ADMIN")
                // Piste d'audit de la plateforme : l'éditeur, et lui seul. Nommée
                // ici et pas laissée au « reste » : c'est le journal des actes de
                // l'éditeur sur les dossiers de TOUS les clients, et le jour où
                // quelqu'un voudra l'ouvrir à un autre rôle, la décision doit se
                // prendre dans ce fichier, visible en revue.
                .requestMatchers("/api/v1/platform-audit/**").hasRole("SUPER_ADMIN")
                // Gestion des utilisateurs : Admin + Super Admin + Admin DU TENANT.
                // ADMIN_TENANT était absent : un administrateur de tenant ne pouvait
                // ni voir son équipe ni lui attribuer un rôle, alors que c'est
                // précisément sa fonction (§16). Il fallait donc passer par l'éditeur
                // de la plateforme pour habiliter le moindre arrivant. La portée reste
                // celle de l'organisation : le service lit le tenant dans le JWT.
                .requestMatchers("/api/v1/users/**")
                    .hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN")
                // Annuaire en lecture restreinte (ADR 0091) : tout membre authentifié
                // de son client, en LECTURE seule. Nommé ici plutôt que laissé au
                // « reste » : élargir ce chemin doit se voir dans ce fichier.
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/v1/directory/**").authenticated()
                .requestMatchers("/api/v1/directory/**").denyAll()
                // Cabinets partenaires. Les trois chemins sont nommes ici, et pas
                // laisses au « reste » : la frontiere entre qui CONSTITUE un
                // portefeuille, qui ACCORDE un acces et qui en BENEFICIE doit se lire
                // dans ce fichier, pas seulement dans trois @PreAuthorize disperses.
                .requestMatchers("/api/v1/partner-firms/**").hasRole("SUPER_ADMIN")
                .requestMatchers("/api/v1/partner-access/**")
                    .hasAnyRole("ADMIN", "ADMIN_TENANT")
                .requestMatchers("/api/v1/partner/**").hasRole("CONSULTANT")
                // Introspection d'une requête déléguée (ADR 0158 §4) : appelée par
                // le moteur avec les jetons de la requête qu'il sert. Le service
                // vérifie lui-même que le jeton de délégation est celui du compte.
                .requestMatchers("/api/v1/delegation/**").authenticated()
                // Tout le reste nécessite une authentification
                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
            )
            // TenantJwtFilter s'exécute AVANT l'authentification Spring Security
            // pour peupler TenantContext avant que les services ne soient appelés
            .addFilterBefore(tenantJwtFilter, UsernamePasswordAuthenticationFilter.class)
            // L'accès d'un auditeur externe se ferme à son échéance (ADR 0159) :
            // APRÈS la validation du jeton, dont il lit la revendication.
            .addFilterAfter(new ExternalAccessDeadlineFilter(clocks.getIfUnique(Clock::systemUTC)),
                    BearerTokenAuthenticationFilter.class)
            // L'annuaire se remplit à la première connexion (ADR 0093) : APRÈS la
            // validation du jeton, jamais sur un jeton refusé.
            .addFilterAfter(new MemberProvisioningFilter(provisioning), BearerTokenAuthenticationFilter.class)
            // Une requête déléguée n'ouvre ici que la lecture de l'annuaire
            // (ADR 0158 §5) : posé après la validation du jeton Keycloak.
            .addFilterAfter(new DelegatedRequestFilter(delegation), BearerTokenAuthenticationFilter.class);

        return http.build();
    }

    /**
     * Convertit les rôles Keycloak (realm_access.roles) en GrantedAuthority Spring Security.
     * Keycloak place les rôles dans le claim {@code realm_access.roles} par défaut.
     */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
            if (realmAccess == null || !realmAccess.containsKey("roles")) {
                return List.of();
            }
            @SuppressWarnings("unchecked")
            Collection<String> roles = (Collection<String>) realmAccess.get("roles");
            return roles.stream()
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role.toUpperCase()))
                    .collect(Collectors.toList());
        });
        return converter;
    }
}
