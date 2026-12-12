package com.openlab.qualitos.quality.dashboards.export.infrastructure;

import com.openlab.qualitos.quality.dashboards.export.application.ReportCoBrandingPort;
import com.openlab.qualitos.quality.dashboards.export.domain.PartnerCoBranding;
import com.openlab.qualitos.quality.delegation.web.DelegatedSessionFilter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Base64;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * La marque de cabinet d'un rapport, demandée à {@code api-core}
 * ({@code GET /api/v1/delegation/report-branding}, ADR 0160).
 *
 * <p><b>Aucun appel hors session déléguée.</b> Une requête d'un membre du
 * client ne porte pas de marque de cabinet : on ne dérange pas {@code api-core}
 * pour l'apprendre.
 *
 * <p><b>En session déléguée, les deux jetons sont propagés</b>, comme pour
 * l'introspection (ADR 0158 §4) : {@code api-core} rejoue la session, et c'est
 * d'elle — pas d'un paramètre — qu'il tire le client, l'accord et le cabinet.
 *
 * <p><b>Échec fermé.</b> Si la réponse ne vient pas, le rapport n'est pas
 * produit : le produire sans la marque que le client a acceptée serait un
 * écart silencieux sur une pièce signée.
 */
public class CoreReportCoBrandingAdapter implements ReportCoBrandingPort {

    static final String PATH = "/api/v1/delegation/report-branding";
    static final String DELEGATION_HEADER = "X-Qualitos-Delegation";

    /** Les deux jetons d'une requête déléguée. */
    public record DelegatedTokens(String bearer, String delegation) {
    }

    /** Ce qu'{@code api-core} rend, au format de son {@code ReportBrandingView}. */
    record Reponse(Marque coBranding) {
    }

    record Marque(String firmName, String brandColor, String logoContentType, String logoBase64) {
    }

    private final String baseUrl;
    private final RestClient client;
    private final Supplier<Optional<DelegatedTokens>> currentRequest;

    public CoreReportCoBrandingAdapter(String baseUrl, RestClient client) {
        this(baseUrl, client, CoreReportCoBrandingAdapter::fromCurrentRequest);
    }

    CoreReportCoBrandingAdapter(String baseUrl, RestClient client,
                                Supplier<Optional<DelegatedTokens>> currentRequest) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        this.client = client;
        this.currentRequest = currentRequest;
    }

    @Override
    public Optional<PartnerCoBranding> forCurrentRequest() {
        Optional<DelegatedTokens> jetons = currentRequest.get();
        if (jetons.isEmpty()) {
            return Optional.empty();
        }
        if (baseUrl.isEmpty()) {
            throw new CoBrandingUnavailableException(
                    "qualitos.core.base-url n'est pas configuré : la marque du cabinet ne peut pas être lue.");
        }
        Reponse r;
        try {
            r = client.get()
                    .uri(baseUrl + PATH)
                    .headers(h -> {
                        h.setBearerAuth(jetons.get().bearer());
                        h.set(DELEGATION_HEADER, jetons.get().delegation());
                    })
                    .retrieve()
                    .body(Reponse.class);
        } catch (RestClientException e) {
            throw new CoBrandingUnavailableException("api-core n'a pas pu dire la marque du cabinet.");
        }
        if (r == null) {
            throw new CoBrandingUnavailableException("api-core a rendu une réponse vide.");
        }
        Marque m = r.coBranding();
        if (m == null) {
            return Optional.empty();
        }
        if (m.firmName() == null || m.firmName().isBlank()) {
            throw new CoBrandingUnavailableException("api-core a rendu une marque sans nom de cabinet.");
        }
        byte[] logo;
        try {
            logo = m.logoBase64() == null ? null : Base64.getDecoder().decode(m.logoBase64());
        } catch (IllegalArgumentException e) {
            throw new CoBrandingUnavailableException("api-core a rendu un logo illisible.");
        }
        return Optional.of(new PartnerCoBranding(m.firmName(), m.brandColor(), m.logoContentType(), logo));
    }

    /**
     * Les deux jetons de la requête en cours, si elle a été admise comme
     * déléguée par {@link DelegatedSessionFilter}. La marque posée par ce filtre
     * fait foi, pas la seule présence de l'en-tête.
     */
    static Optional<DelegatedTokens> fromCurrentRequest() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return Optional.empty();
        }
        var request = attrs.getRequest();
        if (!Boolean.TRUE.equals(request.getAttribute(DelegatedSessionFilter.DELEGATED_ATTRIBUTE))) {
            return Optional.empty();
        }
        String delegation = request.getHeader(DELEGATION_HEADER);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (delegation == null || delegation.isBlank() || !(auth instanceof JwtAuthenticationToken jwt)) {
            return Optional.empty();
        }
        return Optional.of(new DelegatedTokens(jwt.getToken().getTokenValue(), delegation.strip()));
    }
}
