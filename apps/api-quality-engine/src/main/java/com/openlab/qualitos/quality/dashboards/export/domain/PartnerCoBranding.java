package com.openlab.qualitos.quality.dashboards.export.domain;

import java.util.Arrays;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * La marque d'un cabinet à imprimer sur un rapport du client, en plus de ce que
 * le rapport porte déjà (ADR 0160).
 *
 * <p>Elle <b>s'ajoute</b> : le titre, les métadonnées du client et le bloc
 * d'intégrité restent ceux du rapport. Le cabinet apparaît comme celui qui l'a
 * établi pour le compte du client, jamais à sa place.
 *
 * <p>La couleur et le logo sont facultatifs ; le nom, jamais. Une couleur mal
 * formée est ignorée plutôt que de faire échouer un rapport signé : elle a été
 * vérifiée à la saisie, et ne fait qu'habiller.
 *
 * @param firmName        le nom d'usage du cabinet
 * @param brandColor      {@code #RRGGBB}, ou {@code null}
 * @param logoContentType {@code image/png} ou {@code image/jpeg}, ou {@code null}
 * @param logo            les octets du logo, ou {@code null}
 */
public record PartnerCoBranding(String firmName, String brandColor, String logoContentType, byte[] logo) {

    private static final Pattern HEX = Pattern.compile("^#[0-9A-Fa-f]{6}$");

    public PartnerCoBranding {
        Objects.requireNonNull(firmName, "firmName");
        if (brandColor != null && !HEX.matcher(brandColor).matches()) {
            brandColor = null;
        }
        if (logo == null || logo.length == 0 || logoContentType == null) {
            logo = null;
            logoContentType = null;
        } else {
            logo = logo.clone();
        }
    }

    public boolean hasLogo() {
        return logo != null;
    }

    /** Une copie : les octets ne se modifient pas de l'extérieur. */
    @Override
    public byte[] logo() {
        return logo == null ? null : logo.clone();
    }

    /** La couleur en composantes 0..1, ou {@code null} sans couleur. */
    public float[] rgb() {
        if (brandColor == null) {
            return null;
        }
        int v = Integer.parseInt(brandColor.substring(1), 16);
        return new float[]{((v >> 16) & 0xFF) / 255f, ((v >> 8) & 0xFF) / 255f, (v & 0xFF) / 255f};
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof PartnerCoBranding other && firmName.equals(other.firmName)
                && Objects.equals(brandColor, other.brandColor)
                && Objects.equals(logoContentType, other.logoContentType)
                && Arrays.equals(logo, other.logo);
    }

    @Override
    public int hashCode() {
        return Objects.hash(firmName, brandColor, logoContentType, Arrays.hashCode(logo));
    }

    @Override
    public String toString() {
        return "PartnerCoBranding[firmName=" + firmName + ", brandColor=" + brandColor
                + ", logo=" + (logo == null ? "none" : logoContentType + " " + logo.length + " B") + "]";
    }
}
