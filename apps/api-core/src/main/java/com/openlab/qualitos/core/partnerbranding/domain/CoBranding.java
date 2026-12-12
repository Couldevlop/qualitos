package com.openlab.qualitos.core.partnerbranding.domain;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * La marque du cabinet à imprimer sur UN rapport d'un client, et la règle qui
 * décide si elle s'y imprime.
 *
 * <p>Le nom est toujours là ; la couleur et le logo, si le cabinet les a fournis.
 */
public record CoBranding(String firmName, BrandColor color, PartnerLogo logo) {

    public CoBranding {
        Objects.requireNonNull(firmName, "firmName");
    }

    /**
     * La marque d'un cabinet s'imprime sur le rapport d'un client si, et
     * seulement si, toutes ces conditions tiennent :
     *
     * <ul>
     *   <li>l'accord est celui de la session : même accord, même client, même
     *       cabinet ;</li>
     *   <li>le cabinet est un cabinet — pas l'équipe de l'éditeur — et il est
     *       actif ;</li>
     *   <li>le client a accepté la marque du cabinet sur cet accord, et
     *       l'accord est accordé.</li>
     * </ul>
     *
     * Toute autre combinaison rend « pas de marque » : le rapport sort alors tel
     * qu'il sortait avant, au nom du seul client.
     */
    public static Optional<CoBranding> decide(DelegatedReport report, EngagementCoBranding engagement,
                                              FirmFacts firm, PartnerBrand brand) {
        Objects.requireNonNull(report, "report");
        if (engagement == null || firm == null) {
            return Optional.empty();
        }
        boolean memeAccord = engagement.engagementId().equals(report.engagementId());
        boolean memeCabinet = firm.id().equals(report.firmId()) && engagement.firmId().equals(report.firmId());
        if (!memeAccord || !memeCabinet || firm.publisher() || !firm.active()
                || !engagement.coBrandsReportsOf(report.tenantId(), report.firmId())) {
            return Optional.empty();
        }
        UUID marqueDe = brand == null ? null : brand.firmId();
        if (marqueDe != null && !marqueDe.equals(firm.id())) {
            return Optional.of(new CoBranding(firm.name(), null, null));
        }
        return Optional.of(new CoBranding(firm.name(),
                brand == null ? null : brand.color().orElse(null),
                brand == null ? null : brand.logo().orElse(null)));
    }
}
