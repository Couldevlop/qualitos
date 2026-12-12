package com.openlab.qualitos.core.partnerbranding.application;

import com.openlab.qualitos.core.partnerbranding.domain.BrandColor;
import com.openlab.qualitos.core.partnerbranding.domain.CoBranding;
import com.openlab.qualitos.core.partnerbranding.domain.EngagementCoBranding;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrand;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerLogo;

import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/** Ce que l'application rend de la marque des cabinets. */
public final class PartnerBrandingViews {

    private PartnerBrandingViews() {
    }

    /**
     * La marque d'un cabinet vue de la console : la couleur, et si un logo est
     * en place. Les octets ne voyagent pas ici, ils ont leur route.
     */
    public record BrandView(UUID firmId, String brandColor, boolean logoAvailable, String logoSha256) {

        static BrandView of(PartnerBrand brand) {
            return new BrandView(brand.firmId(),
                    brand.color().map(BrandColor::hex).orElse(null),
                    brand.logo().isPresent(),
                    brand.logo().map(PartnerLogo::sha256).orElse(null));
        }
    }

    /** Le consentement d'un client sur un de ses accords. */
    public record ConsentView(UUID engagementId, UUID firmId, boolean allowed, UUID decidedBy, Instant decidedAt) {

        static ConsentView of(EngagementCoBranding c) {
            return new ConsentView(c.engagementId(), c.firmId(), c.allowed(), c.decidedBy(), c.decidedAt());
        }
    }

    /**
     * La marque à imprimer sur un rapport, telle que le moteur la reçoit. Le logo
     * voyage en Base64 : un rapport se produit en un seul aller-retour.
     */
    public record CoBrandingView(String firmName, String brandColor, String logoContentType, String logoBase64) {

        static CoBrandingView of(CoBranding c) {
            PartnerLogo logo = c.logo();
            return new CoBrandingView(c.firmName(),
                    c.color() == null ? null : c.color().hex(),
                    logo == null ? null : logo.contentType(),
                    logo == null ? null : Base64.getEncoder().encodeToString(logo.content()));
        }
    }

    /**
     * La réponse à « ce rapport porte-t-il une marque de cabinet ? ». {@code null}
     * dans {@code coBranding} veut dire non : ce n'est pas une erreur.
     */
    public record ReportBrandingView(CoBrandingView coBranding) {
    }
}
