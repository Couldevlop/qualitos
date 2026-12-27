package com.openlab.qualitos.quality.nonconformity;

import com.openlab.qualitos.quality.authz.application.AuthorizationService;
import com.openlab.qualitos.quality.authz.application.RecordScope;
import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.capa.CapaService;
import com.openlab.qualitos.quality.common.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * LE SECOND REGARD sur la clôture d'un écart.
 *
 * <p>Clore, c'est déclarer « plus rien à faire ici » — donc valider que la
 * résolution tient. La même personne pouvait écrire la résolution puis la
 * clôturer dans la minute : le registre déclarait l'écart traité ET vérifié
 * sans qu'aucun contrôle indépendant n'ait eu lieu, et l'organisation n'avait
 * rien à montrer à un auditeur (ISO 9001 §10.2).
 *
 * <p>Deux mécanismes, et ces bancs les séparent :
 * <ul>
 *   <li>le <b>droit</b> de clore — rôles de pilotage, ou personne désignée sur
 *       cet écart ;</li>
 *   <li>la <b>séparation</b> — personne ne valide son propre travail, quel que
 *       soit son rôle.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class NcSecondRegardTest {

    /**
     * « Ni le PFMEA, ni le plan de surveillance » : la réponse des bancs qui ne
     * mesurent pas cette régle-là. Ce n'est pas un vide -- c'est une décision,
     * et c'est bien celle qu'ils veulent : rien ne doit retenir leur clôture.
     */
    private static final NcDto.CloseRequest SANS_IMPACT =
            new NcDto.CloseRequest(false, false, null, null);

    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID MARIE = UUID.randomUUID();
    private static final UUID ALI = UUID.randomUUID();

    @Mock NonConformityRepository repo;
    @Mock NcTeamMemberRepository teamMembers;
    @Mock CapaService capaService;
    @Mock com.openlab.qualitos.quality.pdca.application.PdcaService pdcaService;
    @Mock com.openlab.qualitos.quality.dmaic.DmaicService dmaicService;
    @Mock org.springframework.context.ApplicationEventPublisher events;
    @Mock RecordScope scope;
    @Mock com.openlab.qualitos.quality.nonconformity.subcategory.NcSubcategoryCatalog subcategories;
    @Mock AuthorizationService authz;
    // SANS CETTE DOUBLURE, Mockito passe `null` au constructeur : la creation
    // d'un ecart appelle le service de recidive, et le banc tombait sur un
    // appel sur rien -- une panne qui ne dit rien de ce qu'il verifie.
    @Mock com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceService
            recurrences;
    @InjectMocks NcService service;

    @BeforeEach
    void setUp() {
        TenantContext.setTenantId(TENANT.toString());
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- la trace des deux gestes ----------

    /**
     * Sans la trace de QUI a résolu, la règle n'a aucune prise : rien ne
     * distingue la personne qui écrit la résolution de celle qui la valide.
     */
    @Test
    void resolve_traceQuiAResolu() {
        NonConformity n = ecart(NcStatus.ACTION_DEFINED);
        enregistre(n);
        // Un ecart sans aucun dossier CAPA ne se resout pas : ce refus a son
        // propre banc. Ici on mesure la TRACE de qui resout, et sans ce dossier
        // le banc mesurerait un invariant qui n est pas le sien.
        when(capaService.hasAnyCaseFor(null, n.getReference())).thenReturn(true);
        connecte(MARIE, "Marie Durand");

        service.resolve(n.getId(), new NcDto.ResolveRequest("remplacé"));

        assertThat(n.getResolvedById()).isEqualTo(MARIE);
        assertThat(n.getResolvedByName()).isEqualTo("Marie Durand");
    }

    /** La trace du second regard lui-même : c'est elle que l'auditeur vient lire. */
    @Test
    void close_traceQuiAClos() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(MARIE);
        enregistre(n);
        jePuisClore();
        connecte(ALI, "Ali Benali");

        service.close(n.getId(), SANS_IMPACT);

        assertThat(n.getStatus()).isEqualTo(NcStatus.CLOSED);
        assertThat(n.getClosedById()).isEqualTo(ALI);
        assertThat(n.getClosedByName()).isEqualTo("Ali Benali");
    }

    // ---------- le second regard est OFFERT, non EXIGÉ (ADR 0145) ----------

    /**
     * Le cœur de la règle d'aujourd'hui : qui a résolu peut clore.
     *
     * <p>Exiger une seconde personne arrêtait les organisations où la même
     * personne constate, traite et clôt, et laissait des écarts entièrement
     * résolus bloqués faute d'un second utilisateur disponible.
     */
    @Test
    void close_parLaPersonneQuiAResolu_passe() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(MARIE);
        enregistre(n);
        jePuisClore();
        connecte(MARIE, "Marie Durand");

        service.close(n.getId(), SANS_IMPACT);

        assertThat(n.getStatus()).isEqualTo(NcStatus.CLOSED);
        // CE QUI DISPARAÎT EST LE BLOCAGE, PAS LA TRACE : les deux gestes
        // restent attribués, et c'est à l'organisation de juger s'il lui
        // convient qu'ils soient d'une même main.
        assertThat(n.getResolvedById()).isEqualTo(MARIE);
        assertThat(n.getClosedById()).isEqualTo(MARIE);
    }

    /** Et la même clôture passe dès qu'une autre personne la porte. */
    @Test
    void close_parQuelquUnDAutre_passe() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(MARIE);
        enregistre(n);
        jePuisClore();
        connecte(ALI, "Ali Benali");

        service.close(n.getId(), SANS_IMPACT);

        assertThat(n.getStatus()).isEqualTo(NcStatus.CLOSED);
    }

    /**
     * Le valideur désigné qui a lui-même résolu clôt sans obstacle.
     *
     * <p>Le cas se présente : on désigne le valideur à l'ouverture, et c'est lui
     * qui finit par mener le traitement. Il porte alors les deux gestes, et le
     * registre le dit.
     */
    @Test
    void close_parLeValideurDesigneQuiAResolu_passe() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(MARIE);
        n.setValidatorId(MARIE);
        enregistre(n);
        connecte(MARIE, "Marie Durand");

        service.close(n.getId(), SANS_IMPACT);

        assertThat(n.getStatus()).isEqualTo(NcStatus.CLOSED);
    }

    /**
     * Les écarts d'AVANT la règle n'ont pas de {@code resolvedById} : ils se
     * closent sans obstacle. Les bloquer faute de trace punirait l'organisation
     * pour une donnée que le logiciel ne collectait pas encore.
     */
    @Test
    void close_ecartDAvantLaRegle_passe() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        enregistre(n);
        jePuisClore();
        connecte(MARIE, "Marie Durand");

        service.close(n.getId(), SANS_IMPACT);

        assertThat(n.getStatus()).isEqualTo(NcStatus.CLOSED);
    }

    // ---------- le droit de clore ----------

    /**
     * Sans rôle ni désignation : 403 MUET. On n'explique pas le modèle de droits
     * à qui n'en a pas, et le refus ne dit rien de l'état de l'écart.
     */
    @Test
    void close_sansDroitNiDesignation_refuse() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        enregistre(n);
        when(authz.has(Permission.NC_CLOSE)).thenReturn(false);
        connecte(ALI, "Ali Benali");

        assertThatThrownBy(() -> service.close(n.getId(), SANS_IMPACT))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(n.getStatus()).isEqualTo(NcStatus.RESOLVED);
    }

    /**
     * La seconde voie, et la raison d'être de la désignation : une organisation
     * qui ne compte qu'un responsable qualité ne pourrait plus rien clore si le
     * droit s'arrêtait aux rôles de pilotage — c'est lui qui résout, et lui seul
     * qui pourrait clore.
     */
    @Test
    void close_parLeValideurDesigne_passe_memeSansLeRole() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(MARIE);
        n.setValidatorId(ALI);
        n.setValidatorName("Ali Benali");
        enregistre(n);
        // Aucun droit de pilotage : c'est la désignation, et elle seule, qui
        // ouvre la clôture.
        lenient().when(authz.has(Permission.NC_CLOSE)).thenReturn(false);
        connecte(ALI, "Ali Benali");

        service.close(n.getId(), SANS_IMPACT);

        assertThat(n.getStatus()).isEqualTo(NcStatus.CLOSED);
    }

    /** Être désigné sur un écart n'ouvre rien sur les autres. */
    @Test
    void close_designeSurUnAutreEcart_refuse() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setValidatorId(UUID.randomUUID());
        enregistre(n);
        when(authz.has(Permission.NC_CLOSE)).thenReturn(false);
        connecte(ALI, "Ali Benali");

        assertThatThrownBy(() -> service.close(n.getId(), SANS_IMPACT))
                .isInstanceOf(AccessDeniedException.class);
    }

    // ---------- le motif, DIT avant le clic ----------

    /**
     * Le bouton s'éteint avec son explication, au lieu de laisser découvrir le
     * refus à qui croyait en avoir fini.
     */
    @Test
    void laFiche_nePorteAucunMotifALaPersonneQuiAResolu() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(MARIE);
        enregistre(n);
        when(capaService.casesOf(null, "NC-2026-0001")).thenReturn(List.of());
        when(capaService.unsettledCasesFor(null, "NC-2026-0001")).thenReturn(List.of());
        connecte(MARIE, "Marie Durand");

        NcDto.Response fiche = service.findById(n.getId());

        // Plus aucun motif ne dépend de QUI LIT la fiche : le bouton de
        // clôture est allumé pour tout le monde (ADR 0145).
        assertThat(fiche.blockers()).isEmpty();
    }

    /** Et le MÊME écart n'en porte aucun non plus pour quelqu'un d'autre. */
    @Test
    void laFiche_nePorteAucunMotifPourQuelquUnDAutre() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(MARIE);
        enregistre(n);
        when(capaService.casesOf(null, "NC-2026-0001")).thenReturn(List.of());
        when(capaService.unsettledCasesFor(null, "NC-2026-0001")).thenReturn(List.of());
        connecte(ALI, "Ali Benali");

        assertThat(service.findById(n.getId()).blockers()).isEmpty();
    }

    // ---------- la désignation elle-même ----------

    /** Le valideur se désigne à l'ouverture, depuis l'annuaire. */
    @Test
    void create_rangeLeValideurDesigne() {
        jePuisClore();
        when(repo.saveAndFlush(org.mockito.ArgumentMatchers.any(NonConformity.class)))
                .thenAnswer(i -> i.getArgument(0));
        connecte(MARIE, "Marie Durand");

        NcDto.Response cree = service.create(new NcDto.CreateRequest(
                "Joint défectueux", "détail", NcCategory.PRODUCT, null, NcSeverity.MAJOR,
                Instant.now(), null, null, null, null, null, NcOrigin.INTERNAL, null,
                null, null, ALI, "Ali Benali", null,
                List.of(new NcDto.TeamMemberRef(MARIE.toString(), "Marie Durand")), null, null));

        assertThat(cree.validatorId()).isEqualTo(ALI);
        assertThat(cree.validatorName()).isEqualTo("Ali Benali");
    }

    // ---------- designer est un acte de gouvernance ----------

    /**
     * ON NE DONNE PAS UN POUVOIR QU'ON N'A PAS.
     *
     * <p>Declarer un ecart est ouvert a tout utilisateur. Sans cette garde,
     * n'importe qui se designait valideur de l'ecart qu'il declare, et gagnait
     * sur lui un droit que le catalogue reserve au pilotage : il suffisait
     * d'attendre qu'un responsable le resolve pour le cloturer soi-meme.
     */
    @Test
    void create_sansLeDroitDeClore_refuseLaDesignation() {
        when(authz.has(Permission.NC_CLOSE)).thenReturn(false);
        connecte(ALI, "Ali Benali");

        assertThatThrownBy(() -> service.create(declaration(ALI, "Ali Benali")))
                .isInstanceOf(AccessDeniedException.class);
    }

    /** Sans designation, la declaration reste ouverte a tous : rien n'y change. */
    @Test
    void create_sansDesignation_resteOuverteATous() {
        when(repo.saveAndFlush(org.mockito.ArgumentMatchers.any(NonConformity.class)))
                .thenAnswer(i -> i.getArgument(0));
        connecte(ALI, "Ali Benali");

        assertThat(service.create(declaration(null, null)).validatorId()).isNull();
        // Le droit de clore n'a meme pas ete demande.
        org.mockito.Mockito.verify(authz, org.mockito.Mockito.never())
                .has(Permission.NC_CLOSE);
    }

    @Test
    void update_sansLeDroitDeClore_refuseLaDesignation() {
        NonConformity n = ecart(NcStatus.OPEN);
        when(repo.findByIdAndTenantId(n.getId(), TENANT)).thenReturn(Optional.of(n));
        when(authz.has(Permission.NC_CLOSE)).thenReturn(false);
        connecte(ALI, "Ali Benali");

        assertThatThrownBy(() -> service.update(n.getId(), modificationValideur(ALI, "Ali Benali")))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(n.getValidatorId()).isNull();
    }

    /**
     * ON NE CHOISIT PAS CELUI QUI NOUS RELIT.
     *
     * <p>Le second regard n'etant plus exige (ADR 0145), lui interdire de
     * nommer qui pourrait le porter n'empecherait plus rien : il clot deja
     * lui-meme. Seul le DROIT de designer reste verifie.
     */
    @Test
    void update_parLAuteurDeLaResolution_designeQuandMeme() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(MARIE);
        when(repo.findByIdAndTenantId(n.getId(), TENANT)).thenReturn(Optional.of(n));
        lenient().when(repo.save(n)).thenReturn(n);
        jePuisClore();
        connecte(MARIE, "Marie Durand");

        service.update(n.getId(), modificationValideur(ALI, "Ali Benali"));

        assertThat(n.getValidatorId()).isEqualTo(ALI);
    }

    /**
     * Mais un AUTRE detenteur du droit peut encore designer : c'est ce qui
     * debloque un ecart resolu dont le valideur a quitte l'organisation.
     */
    @Test
    void update_parQuelquUnDAutre_designeEncoreApresLaResolution() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(MARIE);
        when(repo.findByIdAndTenantId(n.getId(), TENANT)).thenReturn(Optional.of(n));
        lenient().when(repo.save(n)).thenReturn(n);
        jePuisClore();
        connecte(ALI, "Ali Benali");

        service.update(n.getId(), modificationValideur(ALI, "Ali Benali"));

        assertThat(n.getValidatorId()).isEqualTo(ALI);
    }

    /**
     * Une modification qui NE TOUCHE PAS la designation ne reclame pas le droit
     * de clore : corriger la zone d'un ecart resolu reste le geste de qui
     * l'instruit.
     */
    @Test
    void update_quiNeToucheRienALaDesignation_neReclameAucunDroitDeClore() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(MARIE);
        n.setValidatorId(ALI);
        when(repo.findByIdAndTenantId(n.getId(), TENANT)).thenReturn(Optional.of(n));
        lenient().when(repo.save(n)).thenReturn(n);
        connecte(MARIE, "Marie Durand");

        // La zone est en 6e position ; la designation en 14e et 15e, intouchee.
        service.update(n.getId(), new NcDto.UpdateRequest(
                null, null, null, null, null, null, "Atelier 7", null, null, null, null,
                null, null, null, null, null, null, null, null, null));

        assertThat(n.getZone()).isEqualTo("Atelier 7");
        assertThat(n.getValidatorId()).isEqualTo(ALI);
        org.mockito.Mockito.verify(authz, org.mockito.Mockito.never())
                .has(Permission.NC_CLOSE);
    }

    // ---------- le renvoi en modification ----------

    /**
     * LA SECONDE REPONSE DU SECOND REGARD. Clore ou renvoyer : la personne qui
     * valide n'avait que la premiere, et quand l'action corrective ne repondait
     * pas a la cause elle n'avait aucun geste pour le dire -- on telephonait au
     * pilote, et le registre gardait un ecart « resolu » que personne ne
     * cloturait.
     */
    @Test
    void sendBack_rendLEcartAuPilote_etTraceQuiRenvoie() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(MARIE);
        enregistre(n);
        jePuisClore();
        connecte(ALI, "Ali Benali");

        service.sendBack(n.getId(), new NcDto.SendBackRequest(
                "L'action ne repond pas a la cause racine."));

        // ACTION_DEFINED et non OPEN : le renvoi dit que le traitement n'est pas
        // encore bon, pas que l'instruction est a refaire. C'est aussi le seul
        // etat depuis lequel la resolution se reprend.
        assertThat(n.getStatus()).isEqualTo(NcStatus.ACTION_DEFINED);
        assertThat(n.getSentBackAt()).isNotNull();
        assertThat(n.getSentBackById()).isEqualTo(ALI);
        assertThat(n.getSentBackByName()).isEqualTo("Ali Benali");
        assertThat(n.getSentBackReason()).isEqualTo("L'action ne repond pas a la cause racine.");
    }

    /**
     * Le message est FACULTATIF : exiger une justification decouragerait le
     * renvoi lui-meme, et un renvoi sans phrase vaut mieux qu'une cloture de
     * complaisance.
     */
    @Test
    void sendBack_sansMessage_passe() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        enregistre(n);
        jePuisClore();
        connecte(ALI, "Ali Benali");

        service.sendBack(n.getId(), new NcDto.SendBackRequest(null));

        assertThat(n.getStatus()).isEqualTo(NcStatus.ACTION_DEFINED);
        assertThat(n.getSentBackReason()).isNull();
    }

    /**
     * Un message BLANC se range comme pas de message : sans quoi un espace
     * remplacerait par du vide le motif d'un renvoi anterieur.
     */
    @Test
    void sendBack_messageBlanc_neRangeRien() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setSentBackReason("La preuve manquait.");
        enregistre(n);
        jePuisClore();
        connecte(ALI, "Ali Benali");

        service.sendBack(n.getId(), new NcDto.SendBackRequest("   "));

        assertThat(n.getSentBackReason()).isNull();
    }

    /** La MEME porte que la cloture : qui a resolu peut aussi renvoyer. */
    @Test
    void sendBack_parLaPersonneQuiAResolu_passe() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(MARIE);
        enregistre(n);
        jePuisClore();
        connecte(MARIE, "Marie Durand");

        service.sendBack(n.getId(), new NcDto.SendBackRequest(null));

        assertThat(n.getStatus()).isEqualTo(NcStatus.ACTION_DEFINED);
    }

    /** Sans role ni designation : 403 muet, comme la cloture. */
    @Test
    void sendBack_sansDroitNiDesignation_refuse() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        enregistre(n);
        when(authz.has(Permission.NC_CLOSE)).thenReturn(false);
        connecte(ALI, "Ali Benali");

        assertThatThrownBy(() -> service.sendBack(n.getId(), new NcDto.SendBackRequest(null)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(n.getStatus()).isEqualTo(NcStatus.RESOLVED);
    }

    /**
     * QUI PEUT DIRE OUI DOIT POUVOIR DIRE NON. Le valideur designe sans role
     * cloture ; s'il ne pouvait pas renvoyer, la designation ne lui laisserait
     * que l'approbation -- un second regard qui ne peut que valider n'en est
     * pas un.
     */
    @Test
    void sendBack_parLeValideurDesigne_passe_memeSansLeRole() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(MARIE);
        n.setValidatorId(ALI);
        n.setValidatorName("Ali Benali");
        enregistre(n);
        lenient().when(authz.has(Permission.NC_CLOSE)).thenReturn(false);
        connecte(ALI, "Ali Benali");

        service.sendBack(n.getId(), new NcDto.SendBackRequest("Preuve manquante."));

        assertThat(n.getStatus()).isEqualTo(NcStatus.ACTION_DEFINED);
    }

    /**
     * On ne renvoie que ce qui attend une reponse. Un ecart en cours n'a rien a
     * renvoyer -- personne ne l'a encore declare resolu -- et un ecart clos se
     * REPREND, ce qui est un autre geste.
     */
    @Test
    void sendBack_dUnEcartQuiNEstPasResolu_refuse() {
        NonConformity n = ecart(NcStatus.ACTION_DEFINED);
        enregistre(n);
        jePuisClore();
        connecte(ALI, "Ali Benali");

        assertThatThrownBy(() -> service.sendBack(n.getId(), new NcDto.SendBackRequest(null)))
                .isInstanceOf(NcStateException.class)
                .hasMessageContaining("sent back")
                .hasMessageContaining("ACTION_DEFINED");
    }

    @Test
    void sendBack_dUnEcartClos_refuse() {
        NonConformity n = ecart(NcStatus.CLOSED);
        enregistre(n);
        jePuisClore();
        connecte(ALI, "Ali Benali");

        assertThatThrownBy(() -> service.sendBack(n.getId(), new NcDto.SendBackRequest(null)))
                .isInstanceOf(NcStateException.class);
        assertThat(n.getStatus()).isEqualTo(NcStatus.CLOSED);
    }

    /**
     * RIEN N'EST EFFACE. La resolution a eu lieu, elle est datee et signee ; le
     * renvoi est un fait de plus, pas une gomme. Sans cela, l'auditeur ne
     * pourrait plus lire ce que le second regard a repris.
     */
    @Test
    void sendBack_nEffacePasLaResolutionNiSaSignature() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(MARIE);
        n.setResolvedByName("Marie Durand");
        n.setResolutionNote("Joint remplace.");
        Instant resolu = Instant.now().minusSeconds(3600);
        n.setResolvedAt(resolu);
        enregistre(n);
        jePuisClore();
        connecte(ALI, "Ali Benali");

        service.sendBack(n.getId(), new NcDto.SendBackRequest("A revoir."));

        assertThat(n.getResolvedAt()).isEqualTo(resolu);
        assertThat(n.getResolvedById()).isEqualTo(MARIE);
        assertThat(n.getResolvedByName()).isEqualTo("Marie Durand");
        assertThat(n.getResolutionNote()).isEqualTo("Joint remplace.");
    }

    /**
     * ET L'ECART SE RESOUT A NOUVEAU. C'est la raison du retour a
     * ACTION_DEFINED : le pilote corrige, puis redeclare l'ecart resolu sans
     * retraverser l'analyse de cause.
     */
    @Test
    void apresUnRenvoi_lEcartSeResoutANouveau() {
        NonConformity n = ecart(NcStatus.RESOLVED);
        n.setResolvedById(ALI);
        enregistre(n);
        jePuisClore();
        connecte(MARIE, "Marie Durand");
        service.sendBack(n.getId(), new NcDto.SendBackRequest("A revoir."));

        when(capaService.hasAnyCaseFor(null, n.getReference())).thenReturn(true);
        when(capaService.unexecutedCasesFor(null, n.getReference())).thenReturn(List.of());
        connecte(ALI, "Ali Benali");

        service.resolve(n.getId(), new NcDto.ResolveRequest("Action corrigee."));

        assertThat(n.getStatus()).isEqualTo(NcStatus.RESOLVED);
        // Le renvoi reste inscrit : c'est la trace de ce que le second regard a
        // attrape, et elle ne s'efface pas a la resolution suivante.
        assertThat(n.getSentBackAt()).isNotNull();
    }

    // ---------- outils ----------

    private NcDto.CreateRequest declaration(UUID valideur, String nomValideur) {
        return new NcDto.CreateRequest(
                "Joint défectueux", "détail", NcCategory.PRODUCT, null, NcSeverity.MAJOR,
                Instant.now(), null, null, null, null, null, NcOrigin.INTERNAL, null,
                null, null, valideur, nomValideur, null,
                List.of(new NcDto.TeamMemberRef(MARIE.toString(), "Marie Durand")), null, null);
    }

    private NcDto.UpdateRequest modificationValideur(UUID valideur, String nomValideur) {
        return new NcDto.UpdateRequest(
                null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, valideur, nomValideur, null, null, null, null);
    }

    private void jePuisClore() {
        lenient().when(authz.has(Permission.NC_CLOSE)).thenReturn(true);
    }

    private void enregistre(NonConformity n) {
        when(repo.findByIdAndTenantId(n.getId(), TENANT)).thenReturn(Optional.of(n));
        lenient().when(repo.save(n)).thenReturn(n);
    }

    private NonConformity ecart(NcStatus statut) {
        NonConformity n = new NonConformity();
        n.setId(UUID.randomUUID());
        n.setTenantId(TENANT);
        n.setReference("NC-2026-0001");
        n.setTitle("Joint défectueux");
        n.setCategory(NcCategory.PRODUCT);
        n.setSeverity(NcSeverity.MAJOR);
        n.setStatus(statut);
        n.setDetectedAt(Instant.now());
        n.setCreatedAt(Instant.now());
        n.setUpdatedAt(Instant.now());
        return n;
    }

    /** Le sub du jeton, et jamais un identifiant venu du corps de la requête. */
    private static void connecte(UUID sub, String nom) {
        Jwt jeton = Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("sub", sub.toString())
                .claim("name", nom)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jeton, List.of(), sub.toString()));
    }
}
