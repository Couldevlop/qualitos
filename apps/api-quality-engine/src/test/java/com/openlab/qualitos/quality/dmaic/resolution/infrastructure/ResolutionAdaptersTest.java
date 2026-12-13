package com.openlab.qualitos.quality.dmaic.resolution.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.capa.CapaAction;
import com.openlab.qualitos.quality.capa.CapaActionType;
import com.openlab.qualitos.quality.capa.CapaActionStatus;
import com.openlab.qualitos.quality.capa.CapaCase;
import com.openlab.qualitos.quality.capa.CapaStatus;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.dmaic.DmaicPhase;
import com.openlab.qualitos.quality.dmaic.DmaicProject;
import com.openlab.qualitos.quality.dmaic.DmaicProjectRepository;
import com.openlab.qualitos.quality.dmaic.DmaicStatus;
import com.openlab.qualitos.quality.dmaic.resolution.application.ResolutionPorts;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ActionLine;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ActionNature;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ActionStatus;
import com.openlab.qualitos.quality.dmaic.resolution.domain.Person;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionContent;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionNotFoundException;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionSettings;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionSheet;
import com.openlab.qualitos.quality.dmaic.resolution.domain.SheetPhoto;
import com.openlab.qualitos.quality.dmaic.resolution.domain.WhyBranch;
import com.openlab.qualitos.quality.dmaic.resolution.domain.WhyChain;
import com.openlab.qualitos.quality.ishikawa.CauseCategory;
import com.openlab.qualitos.quality.ishikawa.IshikawaCause;
import com.openlab.qualitos.quality.ishikawa.IshikawaDiagram;
import com.openlab.qualitos.quality.ishikawa.IshikawaDiagramRepository;
import com.openlab.qualitos.quality.ishikawa.IshikawaMode;
import com.openlab.qualitos.quality.ishikawa.IshikawaStatus;
import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import com.openlab.qualitos.quality.nonconformity.storage.StorageDisabledException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Les adaptateurs sur un vrai mapping JPA (contexte complet, H2 en mode
 * PostgreSQL) : fiche et paramétrage aller-retour en JSON, photos par
 * emplacement, et la frontière entre clients à chaque lecture.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("web")
@Transactional
class ResolutionAdaptersTest {

    @Autowired ResolutionSheetJpaRepository sheetJpa;
    @Autowired ResolutionSettingsJpaRepository settingsJpa;
    @Autowired ResolutionPhotoJpaRepository photoJpa;
    @Autowired DmaicProjectRepository projectJpa;
    @Autowired IshikawaDiagramRepository ishikawaJpa;
    @Autowired com.openlab.qualitos.quality.capa.CapaCaseRepository capaJpa;
    @Autowired ObjectMapper objectMapper;

    ResolutionAdapters.Json json;
    UUID tenant;
    UUID projet;

    @BeforeEach
    void setup() {
        json = new ResolutionAdapters.Json(objectMapper);
        tenant = UUID.randomUUID();
        DmaicProject p = new DmaicProject();
        p.setTenantId(tenant);
        p.setTitle("Fissures carter");
        p.setProblemStatement("Carters fissurés");
        p.setBlackBeltId(UUID.randomUUID());
        projet = projectJpa.save(p).getId();
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    static ResolutionContent contenu() {
        Person alice = new Person(UUID.randomUUID(), "Alice Martin");
        return new ResolutionContent("Acme", "CL-7", alice, List.of(new Person(UUID.randomUUID(), "Bruno")),
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 20), 2, "V10", "Fissure",
                Map.of("DEF-04", "YES", "DEF-01", "Rayure"), "Mesures", "Tri", "Outil", "Nouvel outil",
                "Contrôle", List.of(new WhyChain(WhyBranch.DETECTION, "Contrôle absent", List.of("Pas prévu"),
                        true, "Ajouter le contrôle")),
                List.of(new ActionLine(LocalDate.of(2026, 10, 2), "Changer", alice, ActionStatus.IN_REVIEW,
                        LocalDate.of(2026, 10, 9), null, 70, "Exemple terminé à 70 %")),
                UUID.randomUUID());
    }

    @Test
    void uneFicheSEnregistreEtSeRelitAChampsEgaux() {
        ResolutionAdapters.Sheets sheets = new ResolutionAdapters.Sheets(sheetJpa, json);
        Instant t0 = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        ResolutionContent contenu = contenu();
        ResolutionSheet neuve = new ResolutionSheet(null, tenant, projet, contenu, UUID.randomUUID(), t0, t0);

        ResolutionSheet saved = sheets.save(neuve);

        assertThat(saved.getId()).isNotNull();
        ResolutionSheet relue = sheets.findByProject(tenant, projet).orElseThrow();
        assertThat(relue.getContent()).isEqualTo(contenu);
        assertThat(relue.getContent().actions().get(0).status()).isEqualTo(ActionStatus.IN_REVIEW);
        assertThat(relue.getContent().whys().get(0).branch()).isEqualTo(WhyBranch.DETECTION);
        assertThat(sheets.findByProject(UUID.randomUUID(), projet)).isEmpty();

        ResolutionSheet modifiee = new ResolutionSheet(saved.getId(), tenant, projet, ResolutionContent.empty(),
                null, t0, t0.plusSeconds(5));
        assertThat(sheets.save(modifiee).getContent()).isEqualTo(ResolutionContent.empty());
        assertThat(sheetJpa.count()).isEqualTo(1);
    }

    @Test
    void uneFicheDUnAutreClientNeSEcritPas() {
        ResolutionAdapters.Sheets sheets = new ResolutionAdapters.Sheets(sheetJpa, json);
        Instant t0 = Instant.now();
        ResolutionSheet saved = sheets.save(new ResolutionSheet(null, tenant, projet, contenu(), null, t0, t0));

        ResolutionSheet usurpee = new ResolutionSheet(saved.getId(), UUID.randomUUID(), projet, contenu(), null, t0, t0);
        assertThatThrownBy(() -> sheets.save(usurpee)).isInstanceOf(ResolutionNotFoundException.class);
    }

    @Test
    void leParametrageSEnregistreSeRelitEtSeRetire() {
        ResolutionAdapters.Settings settings = new ResolutionAdapters.Settings(settingsJpa, json);
        ResolutionSettings d = ResolutionSettings.platformDefaults();
        assertThat(settings.find(tenant)).isEmpty();

        settings.save(tenant, d, UUID.randomUUID(), Instant.now());
        settings.save(tenant, d, UUID.randomUUID(), Instant.now());

        ResolutionSettings relu = settings.find(tenant).orElseThrow();
        assertThat(relu.defaults()).isFalse();
        assertThat(relu.questions()).isEqualTo(d.questions());
        assertThat(relu.failureTypes()).isEqualTo(d.failureTypes());
        assertThat(relu.severities()).isEqualTo(d.severities());
        assertThat(settingsJpa.count()).isEqualTo(1);
        assertThat(settings.find(UUID.randomUUID())).isEmpty();

        settings.reset(tenant);
        assertThat(settings.find(tenant)).isEmpty();
    }

    @Test
    void lesPhotosSeRangentParEmplacement() {
        ResolutionAdapters.Photos photos = new ResolutionAdapters.Photos(photoJpa);
        SheetPhoto p3 = photos.save(photo(3, "k3"));
        photos.save(photo(1, "k1"));

        assertThat(photos.list(tenant, projet)).extracting(SheetPhoto::slot).containsExactly(1, 3);
        assertThat(photos.find(tenant, projet, 3)).get().extracting(SheetPhoto::objectKey).isEqualTo("k3");
        assertThat(photos.find(UUID.randomUUID(), projet, 3)).isEmpty();

        SheetPhoto commentee = photos.save(p3.withRemark("Vue de dessus"));
        assertThat(commentee.remark()).isEqualTo("Vue de dessus");
        assertThat(commentee.objectKey()).isEqualTo("k3");

        assertThatThrownBy(() -> photos.save(new SheetPhoto(p3.id(), UUID.randomUUID(), projet, 3, "k3",
                "image/png", 1, null, null, Instant.now()))).isInstanceOf(ResolutionNotFoundException.class);

        photos.delete(new SheetPhoto(p3.id(), UUID.randomUUID(), projet, 3, "k3", "image/png", 1, null, null,
                Instant.now()));
        assertThat(photos.list(tenant, projet)).hasSize(2);
        photos.delete(p3);
        assertThat(photos.list(tenant, projet)).hasSize(1);

        ResolutionPhotoObjectOwner owner = new ResolutionPhotoObjectOwner(photoJpa);
        assertThat(owner.isReferenced("k1")).isTrue();
        assertThat(owner.isReferenced("k3")).isFalse();
        assertThat(owner.ownerName()).isEqualTo("dmaic-resolution-photo");
    }

    SheetPhoto photo(int slot, String key) {
        return new SheetPhoto(null, tenant, projet, slot, key, "image/png", 42, null, UUID.randomUUID(),
                Instant.now().truncatedTo(ChronoUnit.MILLIS));
    }

    @Test
    void laClotureAutomatiqueNeToucheQuUnProjetActifEtDeSonTenant() {
        ResolutionAdapters.Projects projects = new ResolutionAdapters.Projects(projectJpa);
        Instant maintenant = Instant.parse("2026-10-24T09:00:00Z");

        // Un autre tenant ne clot pas le projet d’autrui.
        assertThat(projects.completeIfSettled(UUID.randomUUID(), projet, maintenant)).isFalse();

        // Actif : la cloture s’inscrit, et la phase passe a CONTROL — un projet
        // clos en phase « Mesurer » se lirait comme un abandon.
        assertThat(projects.completeIfSettled(tenant, projet, maintenant)).isTrue();
        DmaicProject clos = projectJpa.findByIdAndTenantId(projet, tenant).orElseThrow();
        assertThat(clos.getStatus()).isEqualTo(DmaicStatus.COMPLETED);
        assertThat(clos.getPhase()).isEqualTo(DmaicPhase.CONTROL);
        assertThat(clos.getCompletedAt()).isEqualTo(maintenant);

        // Deja clos : rien ne bouge, et la date du premier passage est gardee.
        assertThat(projects.completeIfSettled(tenant, projet, maintenant.plusSeconds(60))).isFalse();
        assertThat(projectJpa.findByIdAndTenantId(projet, tenant).orElseThrow().getCompletedAt())
                .isEqualTo(maintenant);
    }

    @Test
    void leProjetEtLIshikawaSeLisentDansLeTenant() {
        ResolutionAdapters.Projects projects = new ResolutionAdapters.Projects(projectJpa);
        assertThat(projects.find(tenant, projet)).get()
                .extracting(ResolutionPorts.ProjectHeader::id, ResolutionPorts.ProjectHeader::title,
                        ResolutionPorts.ProjectHeader::problemStatement)
                .containsExactly(projet, "Fissures carter", "Carters fissurés");
        // Le JOUR de creation du projet accompagne son en-tete : il sert de date
        // d'ouverture a la fiche tant que personne n'en a saisi une.
        assertThat(projects.find(tenant, projet).orElseThrow().createdOn())
                .isEqualTo(projectJpa.findByIdAndTenantId(projet, tenant).orElseThrow()
                        .getCreatedAt().atZone(java.time.ZoneOffset.UTC).toLocalDate());
        assertThat(projects.find(UUID.randomUUID(), projet)).isEmpty();

        ResolutionAdapters.Ishikawas ishikawas = new ResolutionAdapters.Ishikawas(ishikawaJpa);
        assertThat(ishikawas.exists(tenant, UUID.randomUUID())).isFalse();
        // Un diagramme qui n'est pas chez ce client ne livre rien.
        assertThat(ishikawas.tree(tenant, UUID.randomUUID())).isEmpty();
    }

    /**
     * LES BRANCHES VIENNENT DU MODE, DANS L'ORDRE DE LA METHODE.
     *
     * <p>Un qualiticien lit une arete en s'attendant a Methodes, Main-d'oeuvre,
     * Machines, Matieres, Mesures, Milieu. L'ordre n'est pas trie : les
     * constantes de {@code CauseCategory} sont declarees dans cet ordre, et un
     * {@code EnumSet} itere ainsi. Le banc le FIXE, pour qu'un ajout de
     * categorie range au mauvais endroit de l'enumeration ne passe pas
     * inapercu.
     *
     * <p>Faute de mode, on rend le socle du 6M : une arete sans branche ne se
     * dessinerait pas du tout.
     */
    @Test
    void lesBranchesViennentDuModeDansLOrdreDeLaMethode() {
        assertThat(ResolutionAdapters.Ishikawas.branches(IshikawaMode.SIX_M))
                .containsExactly("Méthodes", "Main-d'œuvre", "Machines", "Matières", "Mesures",
                        "Milieu");
        assertThat(ResolutionAdapters.Ishikawas.branches(IshikawaMode.SEVEN_M))
                .containsExactly("Méthodes", "Main-d'œuvre", "Machines", "Matières", "Mesures",
                        "Milieu", "Management");
        assertThat(ResolutionAdapters.Ishikawas.branches(IshikawaMode.EIGHT_M))
                .containsExactly("Méthodes", "Main-d'œuvre", "Machines", "Matières", "Mesures",
                        "Milieu", "Management", "Moyens financiers");
        assertThat(ResolutionAdapters.Ishikawas.branches(null))
                .isEqualTo(ResolutionAdapters.Ishikawas.branches(IshikawaMode.SIX_M));
    }

    /**
     * LE PORT LIVRE LA PARENTE DES CAUSES, lue sur l'entite.
     *
     * <p>C'est la couche ou le defaut de recette prenait sa source : l'adaptateur
     * lisait la categorie et le libelle, et laissait tomber le parent. Toutes les
     * causes arrivaient donc a plat au rapport, qui les dessinait au meme rang.
     *
     * <p>Le banc tourne sur base REELLE, et c'est necessaire : {@code getCauses()}
     * est une collection paresseuse triee par la base, et c'est precisement son
     * contenu — sous-causes comprises, a plat — qui est en cause ici. Un faux
     * depot aurait rendu l'arbre qu'on souhaite, pas celui que la base rend.
     */
    @Test
    void lePortLivreLaParenteDesCauses() {
        IshikawaDiagram d = new IshikawaDiagram();
        d.setTenantId(tenant);
        d.setProblemStatement("Carters fissurés");
        d.setMode(IshikawaMode.SIX_M);
        d.setStatus(IshikawaStatus.DRAFT);
        d.setOwnerId(UUID.randomUUID());
        IshikawaCause parente = new IshikawaCause();
        parente.setDiagram(d);
        parente.setCategory(CauseCategory.MACHINES);
        parente.setLabel("Outil usé");
        d.getCauses().add(parente);
        IshikawaDiagram enregistre = ishikawaJpa.saveAndFlush(d);
        UUID idParente = enregistre.getCauses().get(0).getId();

        IshikawaCause fille = new IshikawaCause();
        fille.setDiagram(enregistre);
        fille.setParent(enregistre.getCauses().get(0));
        fille.setCategory(CauseCategory.MANPOWER);
        fille.setLabel("Habilitation non vérifiée");
        enregistre.getCauses().add(fille);
        ishikawaJpa.saveAndFlush(enregistre);

        ResolutionPorts.CauseTree arbre =
                new ResolutionAdapters.Ishikawas(ishikawaJpa).tree(tenant, enregistre.getId())
                        .orElseThrow();
        assertThat(arbre.branches()).startsWith("Méthodes", "Main-d'œuvre", "Machines");
        assertThat(arbre.causes())
                .extracting(ResolutionPorts.CauseLine::label, ResolutionPorts.CauseLine::parentId)
                .contains(org.assertj.core.groups.Tuple.tuple("Outil usé", null),
                        org.assertj.core.groups.Tuple.tuple("Habilitation non vérifiée", idParente));
    }

    @Test
    @SuppressWarnings("unchecked")
    void leStockageEteintRepond503() throws Exception {
        ObjectProvider<ObjectStorage> vide = mock(ObjectProvider.class);
        ResolutionAdapters.Storage eteint = new ResolutionAdapters.Storage(vide);
        assertThat(eteint.available()).isFalse();
        assertThatThrownBy(() -> eteint.put("k", "image/png", new byte[1])).isInstanceOf(StorageDisabledException.class);
        assertThatThrownBy(() -> eteint.presignGet("k")).isInstanceOf(StorageDisabledException.class);
        assertThatThrownBy(() -> eteint.delete("k")).isInstanceOf(StorageDisabledException.class);

        ObjectStorage s3 = mock(ObjectStorage.class);
        ObjectProvider<ObjectStorage> plein = mock(ObjectProvider.class);
        when(plein.getIfAvailable()).thenReturn(s3);
        when(s3.presignGet(eq("k"), any(Duration.class))).thenReturn(URI.create("https://s3.test/k").toURL());
        ResolutionAdapters.Storage allume = new ResolutionAdapters.Storage(plein);
        assertThat(allume.available()).isTrue();
        allume.put("k", "image/png", new byte[1]);
        allume.delete("k");
        assertThat(allume.presignGet("k").toString()).isEqualTo("https://s3.test/k");
        verify(s3).put(eq("k"), eq("image/png"), any(byte[].class));
        verify(s3).delete("k");
        verify(s3).presignGet("k", ResolutionAdapters.Storage.PRESIGN_TTL);
    }

    @Test
    void leContexteVientDuJeton() {
        ResolutionAdapters.JwtContext context = new ResolutionAdapters.JwtContext();
        assertThatThrownBy(context::requireTenantId).isInstanceOf(MissingTenantContextException.class);
        TenantContext.setTenantId(tenant.toString());
        assertThat(context.requireTenantId()).isEqualTo(tenant);
    }

    @Test
    void unJsonIlisibleEstUneErreurFranche() {
        assertThatThrownBy(() -> json.read("{", ResolutionContent.class)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> json.read("[", new com.fasterxml.jackson.core.type.TypeReference<List<String>>() {}))
                .isInstanceOf(IllegalStateException.class);
        ResolutionAdapters.Json casse = new ResolutionAdapters.Json(new ObjectMapper() {
            @Override
            public String writeValueAsString(Object value) throws com.fasterxml.jackson.core.JsonProcessingException {
                throw new com.fasterxml.jackson.core.JsonGenerationException("panne", (com.fasterxml.jackson.core.JsonGenerator) null);
            }
        });
        assertThatThrownBy(() -> casse.write(Map.of())).isInstanceOf(IllegalStateException.class);
    }

    /**
     * Le statut du dossier, traduit dans les codes de la fiche.
     *
     * <p>Un dossier REFUSE se lit comme clos : il ne produira rien, et c'est le
     * dossier qu'on ouvre pour en savoir la raison.
     */
    @Test
    void leStatutDuDossierSeTraduitDansLesCodesDeLaFiche() {
        assertThat(ResolutionAdapters.Capas.statut(dossier(null))).isEqualTo(ActionStatus.OPEN);
        assertThat(ResolutionAdapters.Capas.statut(dossier(CapaStatus.OPEN))).isEqualTo(ActionStatus.OPEN);
        assertThat(ResolutionAdapters.Capas.statut(dossier(CapaStatus.IN_PROGRESS)))
                .isEqualTo(ActionStatus.IN_PROGRESS);
        assertThat(ResolutionAdapters.Capas.statut(dossier(CapaStatus.RESOLVED)))
                .isEqualTo(ActionStatus.IN_REVIEW);
        assertThat(ResolutionAdapters.Capas.statut(dossier(CapaStatus.CLOSED))).isEqualTo(ActionStatus.CLOSED);
        assertThat(ResolutionAdapters.Capas.statut(dossier(CapaStatus.REJECTED))).isEqualTo(ActionStatus.CLOSED);
    }

    /**
     * UNE CAPA = UNE ACTION : c'est la date d'achevement de CETTE action qui
     * fait foi. Le dossier se clot apres verification, parfois des semaines
     * apres que l'action a ete faite ; prendre sa date de cloture daterait
     * l'action du jour ou on a fini de la controler.
     */
    @Test
    void laDateDAchevementVientDeLActionQuandLeDossierNEnPorteQuUne() {
        CapaCase c = dossier(CapaStatus.CLOSED);
        c.setClosedAt(Instant.parse("2026-11-30T09:00:00Z"));
        CapaAction action = new CapaAction();
        action.setCompletedAt(Instant.parse("2026-11-12T16:00:00Z"));
        c.getActions().add(action);

        assertThat(ResolutionAdapters.Capas.faitLe(c)).isEqualTo(LocalDate.of(2026, 11, 12));
    }

    /**
     * LA NATURE EST CELLE DE L'ACTION DU DOSSIER : une action passee de
     * corrective a preventive dans le module CAPA doit sortir preventive au
     * rapport client.
     */
    @Test
    void laNatureVientDeLActionDuDossier() {
        CapaCase c = dossier(CapaStatus.CLOSED);
        CapaAction action = new CapaAction();
        action.setActionType(CapaActionType.PREVENTIVE);
        c.getActions().add(action);

        assertThat(ResolutionAdapters.Capas.nature(c)).isEqualTo(ActionNature.PREVENTIVE);
    }

    /** Sans action unique a interroger, le dossier ne dit rien de la nature. */
    @Test
    void sansActionUniqueLeDossierNeDitRienDeLaNature() {
        assertThat(ResolutionAdapters.Capas.nature(dossier(CapaStatus.OPEN))).isNull();
    }

    /** Sans action achevee, la date de cloture du dossier prend le relais. */
    @Test
    void sansActionAcheveeLaDateDuDossierPrendLeRelais() {
        CapaCase c = dossier(CapaStatus.CLOSED);
        c.setClosedAt(Instant.parse("2026-11-30T09:00:00Z"));

        assertThat(ResolutionAdapters.Capas.faitLe(c)).isEqualTo(LocalDate.of(2026, 11, 30));
    }

    /** Un dossier encore ouvert n'a aucune date d'achevement a donner. */
    @Test
    void unDossierOuvertNaPasDeDateDAchevement() {
        assertThat(ResolutionAdapters.Capas.faitLe(dossier(CapaStatus.IN_PROGRESS))).isNull();
    }

    /**
     * UN DOSSIER REFUSE NEST PAS UNE ACTION FAITE. Il se lit comme clos --- il
     * ne produira plus rien --- mais rien n a ete fait : ni date d achevement,
     * ni 100 %.
     */
    @Test
    void unDossierRefuseNestPasUneActionFaite() {
        CapaCase c = dossier(CapaStatus.REJECTED);
        c.setClosedAt(Instant.parse("2026-11-30T09:00:00Z"));

        assertThat(ResolutionAdapters.Capas.faite(c)).isFalse();
        assertThat(ResolutionAdapters.Capas.faitLe(c)).isNull();
    }

    /**
     * L ACTION dit si le travail a eu lieu, le dossier dit ou en est son
     * traitement : une action FAITE dont le dossier reste « resolu » --- le cas
     * de l endiguement --- compte bien comme faite.
     */
    @Test
    void lActionFaiteCompteMemeQuandSonDossierResteEnRevue() {
        CapaCase c = dossier(CapaStatus.RESOLVED);
        CapaAction action = new CapaAction();
        action.setStatus(CapaActionStatus.DONE);
        action.setCompletedAt(Instant.parse("2026-11-12T16:00:00Z"));
        c.getActions().add(action);

        assertThat(ResolutionAdapters.Capas.faite(c)).isTrue();
        assertThat(ResolutionAdapters.Capas.faitLe(c)).isEqualTo(LocalDate.of(2026, 11, 12));
    }

    /** Une action remise en traitement n est plus faite, quoi qu en dise le dossier. */
    @Test
    void uneActionRemiseEnTraitementNestPlusFaite() {
        CapaCase c = dossier(CapaStatus.CLOSED);
        c.setClosedAt(Instant.parse("2026-11-30T09:00:00Z"));
        CapaAction action = new CapaAction();
        action.setStatus(CapaActionStatus.IN_PROGRESS);
        c.getActions().add(action);

        assertThat(ResolutionAdapters.Capas.faite(c)).isFalse();
    }

    /** Sans action unique a interroger, le dossier CLOS fait foi. */
    @Test
    void sansActionUniqueLeDossierClosFaitFoi() {
        assertThat(ResolutionAdapters.Capas.faite(dossier(CapaStatus.CLOSED))).isTrue();
        assertThat(ResolutionAdapters.Capas.faite(dossier(CapaStatus.RESOLVED))).isFalse();
    }

    /** Les dossiers se lisent dans LEUR tenant ; ceux d'ailleurs manquent a l'appel. */
    @Test
    void lesDossiersSeLisentDansLeTenant() {
        ResolutionAdapters.Capas capas = new ResolutionAdapters.Capas(capaJpa);

        assertThat(capas.states(tenant, List.of(UUID.randomUUID()))).isEmpty();
        assertThat(capas.states(tenant, List.of())).isEmpty();
    }

    static CapaCase dossier(CapaStatus statut) {
        CapaCase c = new CapaCase();
        c.setStatus(statut);
        return c;
    }
}
