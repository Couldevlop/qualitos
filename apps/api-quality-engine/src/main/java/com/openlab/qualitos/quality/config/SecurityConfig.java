package com.openlab.qualitos.quality.config;

import com.openlab.qualitos.quality.common.TenantJwtFilter;
import com.openlab.qualitos.quality.delegation.application.DelegatedRequestService;
import com.openlab.qualitos.quality.delegation.web.DelegatedSessionFilter;
import com.openlab.qualitos.quality.externalaccess.web.ExternalAccessDeadlineFilter;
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
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.Ordered;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.time.Clock;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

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
        cfg.setExposedHeaders(List.of("Location","X-Correlation-Id",
                "Content-Disposition","X-Export-Verification-Code","X-Export-Sha256","X-Export-Anchor-Ref",
                // Le PDF du rapport 8D porte son empreinte et son code de vérification
                // dans les en-têtes : sans exposition CORS, le front les lirait vides.
                "X-EightD-Sha256","X-EightD-Verification-Code"));
        cfg.setAllowCredentials(true);
        cfg.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        return source;
    }

    /**
     * CorsFilter enregistre en HIGHEST_PRECEDENCE : tourne AVANT la chaine
     * Spring Security, donc le preflight OPTIONS recoit ses headers CORS et
     * ne hit jamais l'auth. Solution officielle Spring Boot pour les API
     * stateless qui doivent repondre aux preflights cross-origin.
     */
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
                                                   ObjectProvider<DelegatedRequestService> delegation,
                                                   ObjectProvider<Clock> clocks) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsSource))
            .csrf(AbstractHttpConfigurer::disable)
            // En-têtes de sécurité (OWASP A05 — Security Misconfiguration). API JSON
            // stateless : CSP très restrictive, pas d'embarquement en iframe.
            .headers(headers -> headers
                .contentSecurityPolicy(csp ->
                    csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                .frameOptions(frame -> frame.deny())
                .referrerPolicy(ref -> ref.policy(ReferrerPolicy.NO_REFERRER))
                .permissionsPolicyHeader(pp ->
                    pp.policy("geolocation=(), microphone=(), camera=()")))
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // CORS preflight: doit passer sans token.
                .requestMatchers(org.springframework.http.HttpMethod.OPTIONS, "/**").permitAll()
                // Session déléguée (ADR 0158) : les surfaces qui étendraient l'accès
                // sont fermées, sur le chemin même que route le DispatcherServlet.
                .requestMatchers(DelegatedSessionFilter.closedSurfaces()).denyAll()
                // /actuator/health/** et non /actuator/health : les sondes Kubernetes interrogent
                //   les groupes /actuator/health/readiness et /actuator/health/liveness, qui
                //   sont des SOUS-CHEMINS. Avec le motif exact, elles recevaient 401 et le pod
                //   ne passait jamais Ready. Le groupe health reste limité aux endpoints exposés
                //   par management.endpoints (health, info, metrics, prometheus).
                .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()

                // Vérification publique d'un certificat de formation par QR (§19.3) :
                // l'autorité est le code (UUID non devinable), aucune donnée perso interne
                // n'est exposée et la signature ML-DSA est revalidée. Lecture seule.
                .requestMatchers(org.springframework.http.HttpMethod.GET,
                        "/api/v1/academy/public/certificates/*/verify").permitAll()
                // Vérification PUBLIQUE d'un export PDF de dashboard signé (§7.4 — QR code) :
                // pas de JWT, pas de tenant — le code opaque EST l'autorité. Ne renvoie que
                // des faits d'intégrité (booléen + empreinte), jamais de données tenant.
                .requestMatchers(org.springframework.http.HttpMethod.GET,
                        "/api/v1/dashboards/public/exports/*/verify").permitAll()
                // Vérification PUBLIQUE d'un rapport 8D signé (QR code du PDF) : même
                // modèle que les deux précédentes — le code opaque EST l'autorité, et la
                // réponse ne rend que des faits d'intégrité, jamais le contenu du rapport.
                .requestMatchers(org.springframework.http.HttpMethod.GET,
                        "/api/v1/nc/public/8d/*/verify").permitAll()

                // --- H1 (OWASP A01) : durcissement des endpoints SENSIBLES ---
                // On cible les actions d'ADMINISTRATION (plateforme/tenant), d'INTÉGRITÉ
                // et les SUPPRESSIONS, sans casser l'accès qualité courant : les écritures
                // métier (POST/PUT/PATCH de NC, CAPA, 5S, audits, ishikawa, pdca, dmaic…)
                // restent ouvertes à tout authentifié (quality_manager ET user terrain),
                // et la lecture (GET) reste authentifiée simple.
                //
                // Mapping des rôles (CLAUDE.md §16 → rôles realm Keycloak → ROLE_<UPPER>,
                // cf. jwtAuthenticationConverter + infra/keycloak/realm-export.json) :
                //   Super Admin   → super_admin   → ROLE_SUPER_ADMIN
                //   Admin Tenant  → admin_tenant  → ROLE_ADMIN_TENANT
                //   Manager Qualité → quality_manager → ROLE_QUALITY_MANAGER
                // NB : le realm n'a PAS de rôle "admin" nu ; on conserve ROLE_ADMIN par
                // compat (api-core / tokens legacy) MAIS on ajoute ROLE_ADMIN_TENANT pour
                // ne pas verrouiller l'admin de tenant réel (sinon lock-out — cf. ADR 0020).

                // Activation/désactivation des Industry Packs : Admin Tenant / Super Admin.
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/industry-packs/*/activate")
                    .hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN")
                .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/v1/industry-packs/*/activate")
                    .hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN")

                // Activation des modules tenant (transitions d'abonnement) : Admin Tenant / Super Admin.
                // Périmètre des modules d'un tenant : SUPER_ADMIN uniquement.
                // Le socle standard est acquis d'office (modules de base du
                // catalogue) ; tout le reste relève d'une décision de l'éditeur,
                // pas du client. ADMIN_TENANT figurait ici et pouvait donc
                // s'attribuer seul des modules facturés à l'unité. Il conserve la
                // LECTURE (GET), indispensable pour savoir de quoi il dispose.
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/tenant-modules/**")
                    .hasRole("SUPER_ADMIN")

                // Surface PLATEFORME : l'éditeur ouvre et ferme des modules pour un
                // client désigné par le chemin (conséquence technique d'un abonnement
                // enregistré dans api-core). SUPER_ADMIN sur TOUTES les méthodes, la
                // lecture comprise : « quel module pour quel client » est le catalogue
                // clients de l'éditeur, et un admin de tenant n'a pas à le parcourir.
                // Verrou d'URL en plus du @PreAuthorize de classe : une annotation
                // oubliée sur une méthode future ne doit pas ouvrir la surface.
                .requestMatchers("/api/v1/platform/**").hasRole("SUPER_ADMIN")

                // Clés API (création/révocation) : Admin Tenant / Super Admin.
                .requestMatchers("/api/v1/api-keys/**").hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN")

                // Configuration des webhooks sortants : Admin Tenant / Super Admin.
                .requestMatchers("/api/v1/webhooks/**").hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN")

                // Connecteur EHR / HL7 FHIR (§13.3) : gestion des connexions + sync = action
                // d'intégration sensible (secrets, import de signaux patient-safety).
                // Réservé Admin / Admin Tenant / Super Admin.
                .requestMatchers("/api/v1/ehr/**").hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN")

                // Connecteur ERP (SAP / Oracle Fusion / Dynamics, §13.3) : connexions + sync =
                // administration d'intégration tenant (manipule des credentials chiffrés et
                // importe fournisseurs/KPIs). Réservé Admin / Admin Tenant / Super Admin.
                .requestMatchers("/api/v1/erp/**").hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN")

                // Configuration des connecteurs de communication (Teams/Slack/Mattermost) :
                // intégration sortante = administration. Admin Tenant / Super Admin.
                .requestMatchers("/api/v1/comm/**").hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN")

                // Marketplace de packs normatifs (§8.11) : publication/retrait = administration
                // plateforme. Réservé Admin Tenant / Super Admin (la lecture du catalogue passe
                // par GET, gardé ci-dessous au niveau méthode pour rester consultable).
                //
                // CARVE-OUT soumission partenaire : la SOUMISSION d'un pack (POST sur la racine
                // exacte des packs) est ouverte au rôle PARTNER (éditeur partenaire) EN PLUS des
                // admins. L'affinage de l'état et l'acteur restent gérés par @PreAuthorize +
                // ports d'acteur (use-case). Ce matcher PLUS SPÉCIFIQUE précède la règle
                // générique ci-dessous (premier match gagne). La validation / publication
                // (take-review, publish, reject, deprecate) reste réservée Super Admin via
                // @PreAuthorize sur le contrôleur.
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/marketplace/packs")
                    .hasAnyRole("PARTNER", "ADMIN", "ADMIN_TENANT", "SUPER_ADMIN")
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/marketplace/**")
                    .hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN")
                .requestMatchers(org.springframework.http.HttpMethod.PUT, "/api/v1/marketplace/**")
                    .hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN")
                .requestMatchers(org.springframework.http.HttpMethod.PATCH, "/api/v1/marketplace/**")
                    .hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN")

                // Designer de workflow BPMN no-code (§5.4) : l'édition de processus
                // (création / mise à jour / publication / archivage) est une action de
                // pilotage qualité → Admin / Admin Tenant / Super Admin / Manager Qualité.
                // La lecture (GET) reste ouverte aux authentifiés ; la suppression (DELETE)
                // est couverte par la règle DELETE générique plus bas (mêmes rôles).
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/workflow/**")
                    .hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN", "QUALITY_MANAGER")
                .requestMatchers(org.springframework.http.HttpMethod.PUT, "/api/v1/workflow/**")
                    .hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN", "QUALITY_MANAGER")

                // Déclenchement d'un batch d'ancrage blockchain : Admin + Manager Qualité
                // (action d'intégrité légitime côté pilotage qualité). La vérification (GET)
                // reste ouverte aux authentifiés.
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/blockchain/anchor/run")
                    .hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN", "QUALITY_MANAGER")

                // NB : l'écriture directe du journal d'audit (POST /api/v1/audit/events) est
                // verrouillée par @PreAuthorize sur le contrôleur (C1) en plus de la couche URL.
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/audit/events")
                    .hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN")

                // --- Suppressions (DELETE) sur les ressources qualité : action sensible ---
                // Réservées Admin / Super Admin / Manager Qualité (CLAUDE.md §16 : un manager
                // qualité supprime dans son périmètre ; un simple "user" non).
                // CARVE-OUTS terrain : on NE gate PAS les suppressions de capture terrain
                // (NC/5S/audit), explicitement laissées ouvertes aux opérateurs authentifiés
                // (cf. consigne "ne jamais gater les écritures terrain NC/5S/audit").
                // Ces matchers doivent précéder la règle DELETE générique (premier match gagne).
                .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/v1/nc/*/photos/**")
                    .authenticated()
                .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/v1/fives/**")
                    .authenticated()
                .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/v1/audit/**")
                    .authenticated()
                // Annotations collaboratives de dashboard (§7.3) : la suppression est
                // gouvernée au niveau use-case (auteur OU admin tenant). On laisse donc
                // passer tout authentifié ici pour ne pas verrouiller l'auteur "user"
                // simple de supprimer SON propre commentaire (l'autorisation fine 403
                // est appliquée dans DashboardAnnotationService).
                .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/v1/dashboards/annotations/**")
                    .authenticated()
                // Boîte à idées : déposer et voter sont ouverts à tout authentifié
                // (c'en est le principe), l'arbitrage est porté par @PreAuthorize sur
                // le contrôleur. On nomme la surface ici pour qu'elle ne tombe pas
                // dans la règle DELETE générique : retirer SA voix n'est pas une
                // suppression de ressource qualité, et la réserver au manager
                // qualité viderait le vote de son sens.
                .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/v1/ideas/*/vote")
                    .authenticated()
                // Brouillon de demande de changement (MOC, ADR 0087) : son demandeur
                // doit pouvoir le supprimer, et c'est le service qui en décide —
                // brouillon seulement (409 sinon), demandeur ou change.analyze (403
                // sinon), sous @RequiresPermission(change.request) sur le contrôleur.
                // Sans cette ligne, la règle générique ci-dessous répondait 403 sans
                // corps au demandeur « user » avant même que la règle métier soit lue.
                // Un seul segment (« * ») : la ligne n'ouvre que DELETE /changes/{id},
                // aucune sous-ressource ; le paramétrage (/changes/settings) n'expose
                // pas de DELETE et le segment n'étant pas un identifiant, il n'atteint
                // aucune suppression.
                .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/v1/changes/*")
                    .authenticated()
                // Études SPC (ADR 0096) : la suppression relève de l'action spc.manage,
                // réglable par le client dans sa matrice des droits et vérifiée par
                // @RequiresPermission sur le contrôleur. Sans cette ligne, la règle
                // générique ci-dessous refusait le directeur qualité, à qui la
                // plateforme accorde pourtant spc.manage par défaut.
                .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/v1/spc/studies/*")
                    .authenticated()
                // Études Gage R&R (ADR 0097) : même règle, même action spc.manage.
                .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/v1/spc/gage-rr/*")
                    .authenticated()
                // Matrice de compétences (ADR 0098) : retirer un opérateur ou une
                // compétence relève de l'action training.manage, vérifiée par
                // @RequiresPermission. Même raison que pour les études SPC : la règle
                // générique refuserait le directeur qualité, à qui la plateforme
                // l'accorde. Un seul segment : aucune sous-ressource n'en profite.
                .requestMatchers(org.springframework.http.HttpMethod.DELETE,
                        "/api/v1/training/competencies/matrix/operators/*",
                        "/api/v1/training/competencies/matrix/skills/*")
                    .authenticated()
                // Photos de la fiche de résolution DMAIC (ADR 0101) : retirer une
                // photo relève de l'action dmaic.manage, vérifiée par
                // @RequiresPermission, réglable par le client. Un emplacement
                // précis seulement : la fiche elle-même n'expose aucun DELETE.
                .requestMatchers(org.springframework.http.HttpMethod.DELETE,
                        "/api/v1/dmaic/projects/*/resolution/photos/*")
                    .authenticated()
                // Suppression générique de ressource qualité : Manager Qualité ou plus.
                .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/v1/**")
                    .hasAnyRole("ADMIN", "ADMIN_TENANT", "SUPER_ADMIN", "QUALITY_MANAGER")

                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
            )
            .addFilterBefore(tenantJwtFilter, UsernamePasswordAuthenticationFilter.class)
            // L'accès d'un auditeur externe se ferme à son échéance (ADR 0159) :
            // APRÈS la validation du jeton, dont il lit la revendication.
            .addFilterAfter(new ExternalAccessDeadlineFilter(clocks.getIfUnique(Clock::systemUTC)),
                    BearerTokenAuthenticationFilter.class)
            // Les requêtes déléguées (ADR 0158) : APRÈS la validation du jeton
            // Keycloak, revérifiées par api-core et journalisées chez le client.
            .addFilterAfter(new DelegatedSessionFilter(delegation), BearerTokenAuthenticationFilter.class);

        return http.build();
    }

    /**
     * Alias de rôles : le realm nomme le directeur qualité {@code quality_director},
     * le code qualité écrit partout {@code DIRECTOR_QUALITY}. Sans cet alias, un
     * vrai directeur qualité ne correspond à aucune règle et se voit refuser
     * l'approbation d'un control plan — un refus muet, qu'aucun banc Web ne peut
     * voir puisqu'ils fabriquent eux-mêmes l'autorité qu'ils testent.
     *
     * <p>Posé ici, une fois, plutôt que répété dans neuf {@code @PreAuthorize},
     * et dans les deux sens pour qu'un jeton émis par l'une ou l'autre convention
     * ouvre les mêmes portes. Même esprit que la compat ROLE_ADMIN / ROLE_ADMIN_TENANT.
     */
    private static final Map<String, String> ROLE_ALIASES = Map.of(
            "ROLE_QUALITY_DIRECTOR", "ROLE_DIRECTOR_QUALITY",
            "ROLE_DIRECTOR_QUALITY", "ROLE_QUALITY_DIRECTOR");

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
            Set<String> authorities = new LinkedHashSet<>();
            for (String role : roles) {
                String authority = "ROLE_" + role.toUpperCase();
                authorities.add(authority);
                String alias = ROLE_ALIASES.get(authority);
                if (alias != null) authorities.add(alias);
            }
            return authorities.stream()
                    .map(SimpleGrantedAuthority::new)
                    .collect(Collectors.toList());
        });
        return converter;
    }
}
