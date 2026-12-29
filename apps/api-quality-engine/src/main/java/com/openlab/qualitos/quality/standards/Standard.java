package com.openlab.qualitos.quality.standards;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Entrée du catalogue normatif. Deux régimes de propriété cohabitent : les normes de
 * la plateforme (maintenues par le super-admin, {@code ownerTenantId} null, partagées
 * par tous les tenants) et les référentiels d'un tenant ({@code ownerTenantId} renseigné,
 * invisibles aux autres). Voir {@link StandardRepository} pour les règles de visibilité.
 */
@Entity
@Table(name = "standards")
@Getter
@Setter
@NoArgsConstructor
public class Standard {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /**
     * Code stable, ex: "iso-9001", "iso-27001", "iatf-16949" (normes plateforme) ou
     * "PRO-002" (référentiel d'un tenant). Plus unique globalement : l'unicité réelle
     * est portée par les deux index partiels de la migration V108, scopée par
     * {@code ownerTenantId}.
     */
    @Column(nullable = false, length = 100)
    private String code;

    @Column(name = "full_name", nullable = false, length = 500)
    private String fullName;

    @Column(length = 100)
    private String publisher;

    /** Version courante (ex: "2015", "2022"). */
    @Column(name = "current_version", nullable = false, length = 30)
    private String currentVersion;

    @Column(name = "publication_date")
    private LocalDate publicationDate;

    /** Famille : HLS, INDUSTRIAL, HEALTHCARE, FOOD, IT, FINANCE, ENERGY, ... */
    @Column(length = 50)
    private String family;

    /** Liste CSV des codes secteurs applicables (ex: "all" ou "auto,aerospace"). */
    @Column(name = "applicable_industries", columnDefinition = "TEXT")
    private String applicableIndustries;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "certification_body_required", nullable = false)
    private boolean certificationBodyRequired;

    /** Cycle de recertification en mois (ex: 36 pour ISO 9001). */
    @Column(name = "recertification_cycle_months")
    private Integer recertificationCycleMonths;

    /** Liste CSV des codes de normes liées (HLS family, parents). */
    @Column(name = "related_norm_codes", columnDefinition = "TEXT")
    private String relatedNormCodes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StandardStatus status;

    /**
     * Propriétaire du référentiel. {@code null} = norme de la plateforme, livrée
     * par les migrations et lisible par tous les tenants ; renseigné = référentiel
     * appartenant à ce tenant, et invisible à tous les autres.
     */
    @Column(name = "owner_tenant_id")
    private UUID ownerTenantId;

    /** Document GED dont ce référentiel est né. Jamais modifié après création. */
    @Column(name = "source_document_id", updatable = false)
    private UUID sourceDocumentId;

    /** Version publiée de ce document au moment de la création. */
    @Column(name = "source_document_version", updatable = false)
    private Integer sourceDocumentVersion;

    /** Qui a importé cette norme, en attestant du droit d'utiliser son texte (ADR 0182). */
    @Column(name = "imported_by", updatable = false)
    private UUID importedBy;

    /** Quand ; {@code null} pour tout ce qui n'est pas une norme importée. */
    @Column(name = "imported_at", updatable = false)
    private Instant importedAt;

    /**
     * Le texte de ce référentiel peut-il être envoyé à l'IA ? Faux pour une norme importée
     * sans attestation (ADR 0182). Tout chemin qui envoie un intitulé de clause ou un texte
     * d'exigence à l'IA doit le consulter.
     */
    @Column(name = "ai_text_allowed", nullable = false, updatable = false)
    private boolean aiTextAllowed = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "standard", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("orderIndex ASC")
    private List<StandardSection> sections = new ArrayList<>();

    public boolean isImported() {
        return importedAt != null;
    }

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.status == null) {
            this.status = StandardStatus.PUBLISHED;
        }
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }
}
