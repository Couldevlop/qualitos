package com.openlab.qualitos.core.partnerbranding.infrastructure;

import com.openlab.qualitos.core.partnerbranding.domain.BrandColor;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrand;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrandRepository;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerLogo;

import java.util.Optional;
import java.util.UUID;

/** La marque d'un cabinet, sur la table {@code partner_firm_brands}. */
public class PartnerBrandRepositoryAdapter implements PartnerBrandRepository {

    private final PartnerFirmBrandJpaRepository jpa;

    public PartnerBrandRepositoryAdapter(PartnerFirmBrandJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<PartnerBrand> findByFirm(UUID firmId) {
        return jpa.findById(firmId).map(PartnerBrandRepositoryAdapter::toDomain);
    }

    @Override
    public void save(PartnerBrand brand) {
        PartnerFirmBrandJpaEntity row = jpa.findById(brand.firmId()).orElseGet(() -> {
            PartnerFirmBrandJpaEntity neuve = new PartnerFirmBrandJpaEntity();
            neuve.setFirmId(brand.firmId());
            return neuve;
        });
        row.setBrandColor(brand.color().map(BrandColor::hex).orElse(null));
        row.setLogo(brand.logo().orElse(null));
        jpa.save(row);
    }

    static PartnerBrand toDomain(PartnerFirmBrandJpaEntity row) {
        // Relue sans revalider la couleur : elle l'a été à l'écriture, et une
        // règle de contraste durcie plus tard ne doit pas rendre illisible la
        // fiche d'un cabinet. C'est à la prochaine saisie qu'elle s'appliquera.
        BrandColor couleur = row.getBrandColor() == null ? null : restoreColor(row.getBrandColor());
        PartnerLogo logo = row.getLogoContent() == null ? null
                : PartnerLogo.restore(row.getLogoContentType(), row.getLogoContent(), row.getLogoSha256());
        return new PartnerBrand(row.getFirmId(), couleur, logo);
    }

    private static BrandColor restoreColor(String hex) {
        try {
            return new BrandColor(hex);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
