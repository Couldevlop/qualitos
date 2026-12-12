package com.openlab.qualitos.core.partnerbranding.infrastructure;

import com.openlab.qualitos.core.partnerbranding.domain.PartnerLogo;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * La ligne de la marque d'un cabinet (migration V17).
 *
 * <p>Les octets sont en {@code BYTEA}, sans {@code @Lob} : un {@code @Lob} se
 * range en objet large sous PostgreSQL, que la colonne n'est pas. La longueur
 * déclarée est la borne de {@code LogoPolicy}, pour que la base de test la
 * tienne aussi.
 */
@Entity
@Table(name = "partner_firm_brands")
@Getter
@Setter
@NoArgsConstructor
public class PartnerFirmBrandJpaEntity {

    @Id
    @Column(name = "firm_id", updatable = false, nullable = false)
    private UUID firmId;

    @Column(name = "brand_color", length = 7)
    private String brandColor;

    @Column(name = "logo_content_type", length = 32)
    private String logoContentType;

    @Column(name = "logo_size_bytes")
    private Integer logoSizeBytes;

    @Column(name = "logo_sha256", length = 64)
    private String logoSha256;

    @Column(name = "logo_content", length = 524288)
    private byte[] logoContent;

    /** Pose le logo, ou l'efface entièrement : les quatre colonnes vont ensemble. */
    void setLogo(PartnerLogo logo) {
        this.logoContentType = logo == null ? null : logo.contentType();
        this.logoSizeBytes = logo == null ? null : logo.sizeBytes();
        this.logoSha256 = logo == null ? null : logo.sha256();
        this.logoContent = logo == null ? null : logo.content();
    }
}
