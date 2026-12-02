package com.openlab.qualitos.quality.nonconformity;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.Optional;
import java.time.Instant;
import java.util.UUID;

public interface NonConformityRepository
        extends JpaRepository<NonConformity, UUID>, JpaSpecificationExecutor<NonConformity> {

    Page<NonConformity> findByTenantId(UUID tenantId, Pageable pageable);

    /**
     * Les ecarts EXTERNES qui partagent les trois criteres d'une recherche de
     * recidive : categorie, nature du constat, produit.
     *
     * <p>La severite n'en fait volontairement pas partie : le meme defaut est
     * mineur une fois et critique la suivante, et filtrer sur elle masquerait
     * la recidive la plus interessante, celle qui s'aggrave.
     *
     * <p>Lecture seule, bornee par son {@code Pageable} : c'est la liste que la
     * fenetre de creation propose a la relecture.
     */
    java.util.List<NonConformity> findByTenantIdAndOriginAndCategoryAndSubcategoryCodeAndProductId(
            UUID tenantId, NcOrigin origin, NcCategory category, String subcategoryCode,
            UUID productId, Pageable pageable);

    /**
     * La meme recherche, RESTREINTE AUX ECARTS DU DEMANDEUR, pour un lecteur
     * dont la portee ne depasse pas ses propres declarations (ADR 0081).
     *
     * <p>Une requete distincte plutot qu'un filtrage apres coup : filtrer en
     * memoire une page deja plafonnee masquerait des ecarts que le lecteur a le
     * droit de voir, simplement parce que d'autres occupaient les premieres
     * places.
     */
    java.util.List<NonConformity> findByTenantIdAndOriginAndCategoryAndSubcategoryCodeAndProductIdAndReporterId(
            UUID tenantId, NcOrigin origin, NcCategory category, String subcategoryCode,
            UUID productId, UUID reporterId, Pageable pageable);

    /**
     * Les ecarts EXTERNES de ce client parmi une liste d'identifiants : de quoi
     * verifier que les ecarts cites par une declaration de recidive sont bien
     * ceux que le demandeur peut voir.
     */
    java.util.List<NonConformity> findByTenantIdAndOriginAndIdIn(
            UUID tenantId, NcOrigin origin, Collection<UUID> ids);

    Page<NonConformity> findByTenantIdAndStatus(UUID tenantId, NcStatus status, Pageable pageable);

    Page<NonConformity> findByTenantIdAndSeverity(UUID tenantId, NcSeverity severity, Pageable pageable);

    Page<NonConformity> findByTenantIdAndCategory(UUID tenantId, NcCategory category, Pageable pageable);

    Page<NonConformity> findByTenantIdAndStatusAndSeverity(
            UUID tenantId, NcStatus status, NcSeverity severity, Pageable pageable);

    Page<NonConformity> findByTenantIdAndStatusAndCategory(
            UUID tenantId, NcStatus status, NcCategory category, Pageable pageable);

    Page<NonConformity> findByTenantIdAndSeverityAndCategory(
            UUID tenantId, NcSeverity severity, NcCategory category, Pageable pageable);

    Page<NonConformity> findByTenantIdAndStatusAndSeverityAndCategory(
            UUID tenantId, NcStatus status, NcSeverity severity, NcCategory category, Pageable pageable);

    /**
     * Dénombrements pour les tuiles d'en-tête des listes de NC.
     *
     * <p>Compter en base plutôt que charger les entités : l'écran affiche un
     * nombre, pas des lignes. Et compter PAR ORIGINE, parce que la tuile
     * surmonte une liste déjà filtrée — un total toutes origines confondues
     * au-dessus des seules NC internes serait un chiffre juste au mauvais
     * endroit, donc un chiffre faux pour qui le lit.
     */
    long countByTenantId(UUID tenantId);

    long countByTenantIdAndStatus(UUID tenantId, NcStatus status);

    long countByTenantIdAndOrigin(UUID tenantId, NcOrigin origin);

    long countByTenantIdAndOriginAndStatus(UUID tenantId, NcOrigin origin, NcStatus status);

    Optional<NonConformity> findByIdAndTenantId(UUID id, UUID tenantId);

    /** La NC sous verrou d'écriture : deux ouvertures de CAPA simultanées ne créent pas deux dossiers. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<NonConformity> findForUpdateByIdAndTenantId(UUID id, UUID tenantId);

    /** Vrai si la référence générée est déjà prise pour ce tenant (collision improbable). */
    boolean existsByTenantIdAndReference(UUID tenantId, String reference);

    /** Numérotation séquentielle annuelle, par tenant. */
    long countByTenantIdAndReferenceStartingWith(UUID tenantId, String prefix);

    /**
     * Nombre de NC d'une catégorie qui ne sont PAS dans un statut terminal — alimente la
     * répartition des défauts du dashboard exécutif (§7.1). Un compte en base évite de
     * charger les entités juste pour les dénombrer.
     */
    long countByTenantIdAndCategoryAndStatusNotIn(
            UUID tenantId, NcCategory category, Collection<NcStatus> excludedStatuses);

    /**
     * Non-conformités rattachées à une CAPA et pas encore refermées.
     *
     * <p>Sert au verrou de clôture : un dossier d'action corrective ne se clôt
     * pas tant que l'écart qui l'a motivé reste ouvert. Compter suffit — l'écran
     * a besoin du nombre, pas des lignes.
     */
    long countByTenantIdAndCapaCaseIdAndStatusNotIn(UUID tenantId, UUID capaCaseId, java.util.Collection<NcStatus> statuses);

    /**
     * Les écarts encore ouverts, comptés PAR dossier CAPA, en une requête
     * (ADR 0108).
     *
     * <p>Le comptage par dossier existe déjà juste au-dessus, et suffit quand on
     * regarde une fiche. Le plan de travail de l'efficacité, lui, affiche des
     * dizaines de dossiers : l'appeler par ligne transformerait l'affichage d'un
     * écran en dizaines d'allers-retours en base.
     *
     * <p>Rendu en {@code Object[]} — {@code [capaCaseId, count]} — faute de
     * projection plus parlante sans créer un type dont la seule raison d'être
     * serait de porter deux colonnes. L'adaptateur le transforme aussitôt en
     * carte, et rien d'autre ne voit cette forme.
     */
    @org.springframework.data.jpa.repository.Query("""
            select n.capaCaseId, count(n.id) from NonConformity n
            where n.tenantId = :tenantId
              and n.capaCaseId is not null
              and n.status not in :settledStatuses
            group by n.capaCaseId
            """)
    java.util.List<Object[]> countOpenPerCapaCase(
            @org.springframework.data.repository.query.Param("tenantId") UUID tenantId,
            @org.springframework.data.repository.query.Param("settledStatuses")
            java.util.Collection<NcStatus> settledStatuses);

    /**
     * Écart d'origine d'un dossier CAPA, pour l'afficher par son nom plutôt que
     * par un identifiant.
     *
     * <p>Le lien est porté par la NC (colonne {@code capa_case_id}), pas par le
     * dossier : c'est l'écart qui s'escalade en CAPA, pas l'inverse. Plusieurs
     * écarts peuvent pointer vers le même dossier ; on retient le plus ancien,
     * celui qui l'a motivé — {@code findFirst} plutôt qu'une liste, parce
     * qu'un tableau montre une origine, pas un inventaire.
     */
    java.util.Optional<NonConformity> findFirstByTenantIdAndCapaCaseIdOrderByDetectedAtAsc(
            UUID tenantId, UUID capaCaseId);

    /** Repli quand aucune NC ne pointe vers le dossier : la référence saisie à la main. */
    java.util.Optional<NonConformity> findByTenantIdAndReference(UUID tenantId, String reference);

    /**
     * Récidives d'un MÊME mode de défaillance sur un produit, entre deux
     * instants. Sert la mesure d'efficacité des CAPA : c'est le rapprochement
     * qui a du sens — la même défaillance, sur la même pièce.
     *
     * <p>Borne gauche incluse, borne droite EXCLUE : un défaut détecté à
     * l'instant même où le dossier s'ouvre appartient à la période « avant », et
     * ne doit pas être compté deux fois.
     */
    long countByTenantIdAndProductIdAndFmeaItemIdAndDetectedAtGreaterThanEqualAndDetectedAtLessThan(
            UUID tenantId, UUID productId, UUID fmeaItemId, Instant from, Instant to);

    /**
     * Repli quand la non-conformité d'origine n'était rattachée ni à un produit
     * ni à un mode de défaillance : on compte par catégorie. Beaucoup plus
     * large — deux défauts « procédé » n'ont aucune raison d'être le même
     * problème — et l'API le signale comme un rapprochement approché.
     */
    long countByTenantIdAndCategoryAndDetectedAtGreaterThanEqualAndDetectedAtLessThan(
            UUID tenantId, NcCategory category, Instant from, Instant to);
}
