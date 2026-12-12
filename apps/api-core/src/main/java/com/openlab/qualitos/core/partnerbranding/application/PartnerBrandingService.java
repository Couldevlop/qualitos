package com.openlab.qualitos.core.partnerbranding.application;

import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.BrandView;
import com.openlab.qualitos.core.partnerbranding.domain.BrandColor;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrand;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrandRepository;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrandingNotFoundException;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerFirmDirectory;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerLogo;

import java.util.Optional;
import java.util.UUID;

/**
 * La marque d'un cabinet, tenue par l'éditeur dans sa console (ADR 0160).
 *
 * <p>Un cabinet inconnu répond « introuvable » avant toute écriture : une
 * marque orpheline ne serait relue par personne.
 */
public class PartnerBrandingService {

    private final PartnerBrandRepository brands;
    private final PartnerFirmDirectory firms;

    public PartnerBrandingService(PartnerBrandRepository brands, PartnerFirmDirectory firms) {
        this.brands = brands;
        this.firms = firms;
    }

    public BrandView view(UUID firmId) {
        return BrandView.of(load(firmId));
    }

    /** Pose ou retire la couleur ; une saisie vide la retire. */
    public BrandView recolor(UUID firmId, String rawColor) {
        PartnerBrand brand = load(firmId);
        brand.recolor(BrandColor.parseOrNull(rawColor));
        brands.save(brand);
        return BrandView.of(brand);
    }

    public BrandView replaceLogo(UUID firmId, String declaredContentType, byte[] content) {
        PartnerBrand brand = load(firmId);
        brand.replaceLogo(PartnerLogo.upload(declaredContentType, content));
        brands.save(brand);
        return BrandView.of(brand);
    }

    public BrandView removeLogo(UUID firmId) {
        PartnerBrand brand = load(firmId);
        brand.removeLogo();
        brands.save(brand);
        return BrandView.of(brand);
    }

    public Optional<PartnerLogo> logo(UUID firmId) {
        return load(firmId).logo();
    }

    private PartnerBrand load(UUID firmId) {
        if (firmId == null || firms.firm(firmId).isEmpty()) {
            throw new PartnerBrandingNotFoundException("Cabinet introuvable.");
        }
        return brands.findByFirm(firmId).orElseGet(() -> PartnerBrand.empty(firmId));
    }
}
