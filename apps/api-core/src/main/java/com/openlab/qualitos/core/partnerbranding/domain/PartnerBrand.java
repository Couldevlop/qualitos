package com.openlab.qualitos.core.partnerbranding.domain;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * La marque d'un cabinet : sa couleur et son logo, l'un et l'autre facultatifs.
 *
 * <p>Une marque vide est un état normal — le cabinet qui n'a rien fourni. Elle
 * n'empêche pas un rapport de nommer le cabinet : le nom suffit à dire qui a
 * établi le document, la marque ne fait que l'habiller.
 */
public final class PartnerBrand {

    private final UUID firmId;
    private BrandColor color;
    private PartnerLogo logo;

    public PartnerBrand(UUID firmId, BrandColor color, PartnerLogo logo) {
        this.firmId = Objects.requireNonNull(firmId, "firmId");
        this.color = color;
        this.logo = logo;
    }

    /** La marque d'un cabinet qui n'a encore rien fourni. */
    public static PartnerBrand empty(UUID firmId) {
        return new PartnerBrand(firmId, null, null);
    }

    public UUID firmId() {
        return firmId;
    }

    public Optional<BrandColor> color() {
        return Optional.ofNullable(color);
    }

    public Optional<PartnerLogo> logo() {
        return Optional.ofNullable(logo);
    }

    /** Pose ou retire la couleur ({@code null} : pas de couleur). */
    public void recolor(BrandColor newColor) {
        this.color = newColor;
    }

    public void replaceLogo(PartnerLogo newLogo) {
        this.logo = Objects.requireNonNull(newLogo, "newLogo");
    }

    /** Retire le logo ; la couleur reste. */
    public void removeLogo() {
        this.logo = null;
    }
}
