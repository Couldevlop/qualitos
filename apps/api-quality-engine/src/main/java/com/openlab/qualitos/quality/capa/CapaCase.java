package com.openlab.qualitos.quality.capa;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "capa_cases")
@Getter
@Setter
@NoArgsConstructor
public class CapaCase {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CapaType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CapaCriticity criticity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CapaStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 30)
    private CapaSourceType sourceType;

    @Column(name = "source_ref", length = 255)
    private String sourceRef;

    /**
     * Le projet DMAIC d'origine, DESIGNE PAR SON IDENTIFIANT.
     *
     * <p>{@code sourceRef} porte le TITRE du projet, parce que c'est lui qui
     * s'affiche. Mais un titre se corrige, et deux projets peuvent le
     * partager : s'y fier pour retrouver le projet aurait fait disparaitre le
     * renvoi au premier renommage, sans erreur et sans trace.
     *
     * <p>Nul pour la quasi-totalite des dossiers, qui ne naissent pas d'un
     * projet, et pour ceux ouverts avant cette colonne.
     */
    @Column(name = "source_dmaic_project_id")
    private UUID sourceDmaicProjectId;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    /**
     * Le libellé du pilote, recopié depuis l'annuaire à sa désignation (ADR 0088).
     *
     * <p>Même raison que pour le vérificateur : un compte désactivé ne doit pas
     * effacer le nom de qui pilotait le dossier. Nul sur les dossiers ouverts
     * avant cette colonne, ou par un automate qui ne connaît pas de nom.
     */
    @Column(name = "owner_name", length = 255)
    private String ownerName;

    /** Lien optionnel vers la cause Ishikawa identifiée comme racine. */
    @Column(name = "root_cause_id")
    private UUID rootCauseId;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    /** Vérification de l'efficacité du CAPA après mise en oeuvre (true si efficace). */
    @Column(name = "effectiveness_verified")
    private Boolean effectivenessVerified;

    @Column(name = "effectiveness_verified_at")
    private Instant effectivenessVerifiedAt;

    /**
     * Le critère d'efficacité : la phrase qui dit à quoi on reconnaîtra que
     * l'action a marché — « zéro erreur de référence sur 90 jours » (ADR 0108).
     *
     * <p>Il vit sur le DOSSIER et non sur l'évaluation parce qu'il doit précéder
     * la mesure. Sans lui, le critère se décidait au moment de juger, par la
     * personne qui avait mené l'action, en regardant le résultat obtenu : un
     * critère écrit après la mesure n'est pas un critère, c'est un commentaire.
     *
     * <p>L'évaluation le RECOPIE dans son enregistrement. Le modifier ici ne
     * doit pas réécrire celui sur lequel une évaluation passée s'est prononcée —
     * même raison que {@code verificationAssigneeName}, recopié de l'annuaire.
     */
    @Column(name = "effectiveness_criterion", columnDefinition = "TEXT")
    private String effectivenessCriterion;

    /**
     * Le commentaire d'efficacité : la note libre qui accompagne les preuves du
     * dossier — « vérifié sur trois cycles, aucun rebut entre le 2 et le 20 ».
     *
     * <p>Trois textes voisins cohabitent sur un dossier, et les confondre coûte
     * cher : {@code effectivenessCriterion} dit ce qu'on MESURERA et se pose à
     * l'ouverture ; le commentaire d'une évaluation porte un JUGEMENT rendu,
     * signé par son auteur ; celui-ci n'est ni l'un ni l'autre. Il court à côté
     * des pièces, avant tout verdict, et personne n'est tenu de le remplir.
     */
    @Column(name = "effectiveness_comment", columnDefinition = "TEXT")
    private String effectivenessComment;

    /**
     * Une vérification d'efficacité est-elle EXIGÉE sur ce dossier ?
     *
     * <p>À distinguer de {@code effectivenessVerified}, qui dit si elle a eu
     * lieu. Sans cette exigence, rien ne séparait un dossier qu'on a
     * délibérément choisi de ne pas vérifier d'un dossier qu'on a oublié de
     * vérifier — et c'est la première question d'un auditeur.
     *
     * <p>{@code null} veut dire « pas encore tranché », et ce n'est pas la même
     * chose que {@code false} : dire « non » est une décision, qui se lit.
     */
    @Column(name = "verification_required")
    private Boolean verificationRequired;

    /** À qui la vérification est confiée. Identifiant de l'annuaire du client. */
    @Column(name = "verification_assignee_id")
    private UUID verificationAssigneeId;

    /**
     * Le libellé du vérificateur, recopié depuis l'annuaire.
     *
     * <p>Recopié et non résolu à la lecture : un compte désactivé ou supprimé ne
     * doit pas effacer le nom de qui a vérifié. Un dossier CAPA se relit des
     * années après, souvent en audit, et « (utilisateur inconnu) » y vaudrait
     * aveu de négligence.
     */
    @Column(name = "verification_assignee_name", length = 255)
    private String verificationAssigneeName;

    /** Ce qu'il faut vérifier, et comment. Texte libre : aucune liste ne suffirait. */
    @Column(name = "verification_instructions", columnDefinition = "TEXT")
    private String verificationInstructions;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "capa", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("createdAt ASC")
    private List<CapaAction> actions = new ArrayList<>();

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.status == null) {
            this.status = CapaStatus.OPEN;
        }
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }
}
