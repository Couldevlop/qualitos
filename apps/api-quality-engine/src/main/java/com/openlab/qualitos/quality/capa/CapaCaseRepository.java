package com.openlab.qualitos.quality.capa;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CapaCaseRepository extends JpaRepository<CapaCase, UUID> {

    Page<CapaCase> findByTenantId(UUID tenantId, Pageable pageable);

    Page<CapaCase> findByTenantIdAndStatus(UUID tenantId, CapaStatus status, Pageable pageable);

    Optional<CapaCase> findByIdAndTenantId(UUID id, UUID tenantId);

    /**
     * Les dossiers qui concernent un utilisateur (ADR 0081) : il les pilote, il en
     * vérifie l'efficacité, ou une de leurs actions lui est confiée — à mener ou
     * à vérifier (ADR 0144). Filtré en base, pour que la pagination reste juste.
     * Un statut nul ne filtre pas.
     */
    @Query("""
            select c from CapaCase c
            where c.tenantId = :tenantId
              and (:status is null or c.status = :status)
              and (:criticity is null or c.criticity = :criticity)
              and (:ownerId is null or c.ownerId = :ownerId)
              and (cast(:dueBefore as date) is null or (c.dueDate is not null and c.dueDate <= :dueBefore))
              and (:anySource = true or c.sourceType in :sourceTypes)
              and (c.ownerId = :user
                   or c.verificationAssigneeId = :user
                   or exists (select a.id from CapaAction a
                              where a.capa = c
                                and (a.assigneeId = :user or a.verificationAssigneeId = :user)))
            """)
    Page<CapaCase> findConcerning(@Param("tenantId") UUID tenantId, @Param("status") CapaStatus status,
                                  @Param("criticity") CapaCriticity criticity,
                                  @Param("ownerId") UUID ownerId,
                                  @Param("dueBefore") LocalDate dueBefore,
                                  @Param("anySource") boolean anySource,
                                  @Param("sourceTypes") Collection<CapaSourceType> sourceTypes,
                                  @Param("user") UUID user, Pageable pageable);

    /**
     * La liste du registre, filtrée en base par statut, criticité et pilote ; un
     * filtre nul ne filtre pas.
     *
     * <p>Le pilote est filtré EN BASE et non sur la page rendue : filtrer après
     * coup n'aurait retenu que les dossiers de cette personne présents sur la
     * page courante, et le compteur aurait annoncé le total de tous les autres.
     *
     * <p>{@code dueBefore} retient les dossiers à échoir à cette date ou avant.
     * UN DOSSIER SANS ÉCHÉANCE EST ÉCARTÉ : on demande « ce qui tombe avant le
     * 15 », et un dossier qui ne tombe jamais n'est pas une réponse à cette
     * question.
     *
     * <p>{@code sourceTypes} retient les dossiers nés d'une de ces origines ;
     * {@code anySource} lève ce filtre. Une liste et non une valeur : « autres
     * sources » en regroupe plusieurs.
     */
    @Query("""
            select c from CapaCase c
            where c.tenantId = :tenantId
              and (:status is null or c.status = :status)
              and (:criticity is null or c.criticity = :criticity)
              and (:ownerId is null or c.ownerId = :ownerId)
              and (cast(:dueBefore as date) is null or (c.dueDate is not null and c.dueDate <= :dueBefore))
              and (:anySource = true or c.sourceType in :sourceTypes)
            """)
    Page<CapaCase> search(@Param("tenantId") UUID tenantId, @Param("status") CapaStatus status,
                          @Param("criticity") CapaCriticity criticity,
                          @Param("ownerId") UUID ownerId,
                          @Param("dueBefore") LocalDate dueBefore,
                          @Param("anySource") boolean anySource,
                          @Param("sourceTypes") Collection<CapaSourceType> sourceTypes, Pageable pageable);

    /**
     * Les dossiers clos d'un tenant, du plus récent au plus ancien.
     *
     * <p>Non paginée à dessein : la mesure d'efficacité les parcourt tous pour
     * rendre une moyenne, et une moyenne calculée sur une page n'aurait aucun
     * sens. Le volume est celui des CAPA CLOSES d'un tenant, pas de son
     * historique complet de non-conformités.
     */
    List<CapaCase> findByTenantIdAndStatusOrderByClosedAtDesc(UUID tenantId, CapaStatus status);

    /**
     * Les dossiers dont l'efficacité a été répondue « oui », TOUS STATUTS.
     *
     * <p>Tous statuts, parce que c'est ce que mesure l'écran de récidive : un
     * dossier encore ouvert peut porter un « oui » prononcé sur une action, et
     * c'est justement celui-là qu'une récidive vient démentir.
     *
     * <p>LE « OUI » EST LA QUESTION, PAS SA REPONSE. Cette methode interrogeait
     * {@code effectivenessVerified}, qui dit « la verification a eu lieu et
     * elle est concluante » ; la specification demande les dossiers pour
     * lesquels on a REPONDU OUI a l'evaluation d'efficacite, c'est-a-dire
     * {@code verificationRequired}. L'ecart se voyait en recette : sur quatre
     * dossiers portant la question, un seul s'affichait -- le seul deja juge
     * efficace. Les trois autres etaient introuvables a l'endroit meme ou
     * l'on vient mesurer si la CAPA a tenu, et nul ne pouvait les y juger.
     *
     * <p>Le champ porte d'ailleurs sa propre mise en garde : « a distinguer de
     * {@code effectivenessVerified}, qui dit si elle a eu lieu ».
     */
    List<CapaCase> findByTenantIdAndVerificationRequiredTrueOrderByClosedAtDesc(UUID tenantId);

    /**
     * Les dossiers qui entrent dans la boucle d'efficacité (ADR 0108) : tous
     * ceux dont le statut n'est pas exclu — en pratique, tous sauf les dossiers
     * rejetés, qui n'ont jamais été instruits et dont il n'y a rien à juger.
     *
     * <p><b>Les actions sont chargées AVEC le dossier</b> ({@code left join
     * fetch}). Sans cela, le plan de travail déclenche une requête par ligne
     * pour compter les actions réalisées — exactement le défaut que le port
     * d'évaluation interdit dans son contrat. {@code distinct} est nécessaire
     * parce que la jointure duplique le dossier autant de fois qu'il a
     * d'actions.
     *
     * <p><b>Seuls les dossiers dont UNE ACTION attend sa vérification</b>
     * d'efficacité (ADR 0073, 0088, 0131). Ce plan juge l'EFFET d'une action :
     * sans cette décision il n'y a rien à juger, et la ligne ne faisait
     * qu'allonger une liste de travaux à ne pas faire. {@code null} n'est pas
     * un oui : c'est la question laissée ouverte.
     *
     * <p>Le prédicat porte sur l'ACTION et non sur le dossier, et c'est ce qui
     * le rend juste. L'ADR 0131 pose que chaque action porte sa propre
     * évaluation ; c'est elle que {@code verifyAction} interroge, et elle peut
     * s'écarter de la décision prise à l'ouverture. Un dossier d'ENDIGUEMENT
     * SEUL s'en trouve exclu sans qu'on ait à l'écrire : le domaine refuse
     * toute vérification sur une action de confinement -- elle ne promet aucun
     * effet à mesurer -- de sorte qu'aucune de ses actions ne peut porter le
     * drapeau. Un dossier SANS AUCUNE action en est exclu de même : il n'y a
     * rien à juger, et son obstacle à lui est le décompte des actions, que le
     * registre dit déjà.
     *
     * <p><b>Le oui du dossier gouverne les actions qui n'ont rien tranché.</b>
     * La décision de vérifier vit à deux niveaux : sur le dossier (ADR
     * 0073/0108) et sur l'action (ADR 0131). N'admettre un dossier que par ses
     * actions l'a fait disparaître de ce plan dès que le oui n'était écrit que
     * sur lui — ce qui est le cas de deux chemins courants : la fiche CAPA
     * ({@code updateCase} ne touche aucune action) et toute ligne antérieure à
     * V177, qui a créé les colonnes de l'action SANS reprise. Le dossier
     * restait au registre et sortait du plan : l'écart était invisible.
     *
     * <p>Le repli lit {@code NULL} pour ce que l'ADR 0131 dit qu'il est — « la
     * question n'a pas été tranchée pour cette action » — et non pour un
     * « non ». Trois bornes l'empêchent de trop ramener : un « non » explicite
     * sur une action PRIME (sinon répondre ne servirait à rien) ; il faut une
     * action qui ne soit pas un endiguement (le confinement arrête l'effet sans
     * supprimer la cause, il ne promet rien à mesurer) ; et le dossier doit
     * lui-même dire oui.
     *
     * <p>Non paginée à dessein, comme la mesure par récidive : les indicateurs
     * portent sur l'ensemble, et un taux calculé sur une page n'aurait aucun
     * sens. C'est le service qui borne ce qu'il AFFICHE, et qui le dit.
     */
    @Query("""
            select distinct c from CapaCase c
            left join fetch c.actions
            where c.tenantId = :tenantId
              and c.status not in :excludedStatuses
              and (exists (select a.id from CapaAction a
                           where a.capa = c and a.verificationRequired = true)
                   or (c.verificationRequired = true
                       and not exists (select a.id from CapaAction a
                                       where a.capa = c
                                         and a.verificationRequired is not null)
                       and exists (select a.id from CapaAction a
                                   where a.capa = c
                                     and a.actionType <> com.openlab.qualitos.quality.capa.CapaActionType.CONTAINMENT)))
            """)
    List<CapaCase> findForEffectivenessBoard(
            @Param("tenantId") UUID tenantId,
            @Param("excludedStatuses") Collection<CapaStatus> excludedStatuses);

    /**
     * Le même périmètre, restreint aux dossiers qui CONCERNENT un utilisateur
     * (ADR 0081) : il les pilote, il en vérifie l'efficacité, ou une de leurs
     * actions lui est confiée.
     *
     * <p>Même exclusion que la précédente : une action à vérifier.
     *
     * <p>Une seconde requête plutôt qu'un {@code :user is null} dans la
     * précédente : c'est le choix déjà fait pour le registre paginé, et il évite
     * de confier à chaque base le typage d'un paramètre nul.
     *
     * <p>Le {@code exists} porte sur les actions et non sur la jointure
     * ramenée : filtrer sur {@code join fetch} restreindrait la COLLECTION
     * chargée — le dossier arriverait avec les seules actions de cet
     * utilisateur, et son décompte « 1/1 faite » serait faux.
     */
    @Query("""
            select distinct c from CapaCase c
            left join fetch c.actions
            where c.tenantId = :tenantId
              and c.status not in :excludedStatuses
              and (exists (select a.id from CapaAction a
                           where a.capa = c and a.verificationRequired = true)
                   or (c.verificationRequired = true
                       and not exists (select a.id from CapaAction a
                                       where a.capa = c
                                         and a.verificationRequired is not null)
                       and exists (select a.id from CapaAction a
                                   where a.capa = c
                                     and a.actionType <> com.openlab.qualitos.quality.capa.CapaActionType.CONTAINMENT)))
              and (c.ownerId = :user
                   or c.verificationAssigneeId = :user
                   or exists (select a.id from CapaAction a
                              where a.capa = c
                                and (a.assigneeId = :user or a.verificationAssigneeId = :user)))
            """)
    List<CapaCase> findForEffectivenessBoardConcerning(
            @Param("tenantId") UUID tenantId,
            @Param("excludedStatuses") Collection<CapaStatus> excludedStatuses,
            @Param("user") UUID user);

    /** Le dossier existe-t-il dans ce client ? Sans le charger. */
    boolean existsByIdAndTenantId(UUID id, UUID tenantId);

    /**
     * Ce dossier concerne-t-il cet utilisateur (ADR 0081) ?
     *
     * <p>Répondu en base, et non en chargeant le dossier pour interroger
     * {@code CapaScope} : la question porte sur les actions, dont la collection
     * est paresseuse — y répondre en mémoire demanderait une session ouverte et
     * ramènerait tout le dossier pour ne rendre qu'un oui ou un non. Le
     * prédicat est donc écrit ici, comme il l'est déjà pour le registre
     * paginé ; {@code CapaScope.concerns} en reste la définition de référence,
     * et les deux doivent changer ensemble.
     */
    @Query("""
            select count(c.id) > 0 from CapaCase c
            where c.id = :id
              and c.tenantId = :tenantId
              and (c.ownerId = :user
                   or c.verificationAssigneeId = :user
                   or exists (select a.id from CapaAction a
                              where a.capa = c
                                and (a.assigneeId = :user or a.verificationAssigneeId = :user)))
            """)
    boolean existsConcerning(@Param("id") UUID id, @Param("tenantId") UUID tenantId,
                             @Param("user") UUID user);

    /**
     * Idempotence des CAPA auto-générées (ex. dérive IoT) : vrai si une CAPA
     * non terminale existe déjà pour la même origine. Évite le spam d'une CAPA
     * par mesure tant que la précédente n'est pas clôturée.
     */
    /**
     * Les dossiers ouverts depuis une même origine, du plus ancien au plus
     * récent : le tableau « Traitement » d'une fiche de risque.
     */
    List<CapaCase> findByTenantIdAndSourceTypeAndSourceRefOrderByCreatedAtAsc(
            UUID tenantId, CapaSourceType sourceType, String sourceRef);

    boolean existsByTenantIdAndSourceTypeAndSourceRefAndStatusIn(
            UUID tenantId, CapaSourceType sourceType, String sourceRef, Collection<CapaStatus> statuses);

    /** Le dossier actif le plus récent ouvert depuis une même origine, s'il y en a un. */
    Optional<CapaCase> findFirstByTenantIdAndSourceTypeAndSourceRefAndStatusInOrderByCreatedAtDesc(
            UUID tenantId, CapaSourceType sourceType, String sourceRef, Collection<CapaStatus> statuses);

    /**
     * CAPA encore ouvertes dont l'échéance est dépassée — alimente les « risques majeurs »
     * du dashboard exécutif (§7.1). Triées par échéance croissante : le plus en retard
     * d'abord.
     */
    List<CapaCase> findTop10ByTenantIdAndStatusNotInAndDueDateBeforeOrderByDueDateAsc(
            UUID tenantId, Collection<CapaStatus> excludedStatuses, LocalDate before);
}
