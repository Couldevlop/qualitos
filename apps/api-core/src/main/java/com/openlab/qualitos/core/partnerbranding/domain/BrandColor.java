package com.openlab.qualitos.core.partnerbranding.domain;

import com.openlab.qualitos.core.tenant.ContrastGuard;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * La couleur de marque d'un cabinet, telle qu'elle s'imprime sur un rapport.
 *
 * <p><b>Mesurée sur le blanc du papier</b>, au seuil AA de WCAG 2.2 (4,5:1), avec
 * la même règle que la couleur d'un client ({@link ContrastGuard}). Un rapport
 * se lit imprimé, parfois photocopié : une couleur pâle y ferait disparaître la
 * mention du cabinet, c'est-à-dire précisément ce qu'elle sert à montrer.
 *
 * <p>Forme longue en majuscules : la base n'en tient pas d'autre, et deux
 * écritures d'une même couleur ne doivent pas pouvoir coexister.
 */
public record BrandColor(String hex) {

    /** Le fond contre lequel la couleur se mesure : la page d'un rapport. */
    public static final String PAPER = "#FFFFFF";

    private static final Pattern HEX = Pattern.compile("^#[0-9A-F]{6}$");

    public BrandColor {
        if (hex == null || !HEX.matcher(hex).matches()) {
            throw new PartnerBrandingRejectedException(PartnerBrandingRejectedException.Reason.COLOR,
                    "couleur attendue en notation #RRGGBB, reçu : " + hex);
        }
        try {
            ContrastGuard.requireReadable(hex, PAPER);
        } catch (IllegalArgumentException e) {
            throw new PartnerBrandingRejectedException(PartnerBrandingRejectedException.Reason.COLOR,
                    e.getMessage());
        }
    }

    /**
     * Lit une couleur saisie, dans la casse qu'on veut, et rend {@code null}
     * pour une saisie vide : « pas de couleur » est un choix admis.
     */
    public static BrandColor parseOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return new BrandColor(raw.strip().toUpperCase(Locale.ROOT));
    }
}
