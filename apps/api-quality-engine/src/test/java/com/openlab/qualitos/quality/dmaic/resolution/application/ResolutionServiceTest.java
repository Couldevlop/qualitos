package com.openlab.qualitos.quality.dmaic.resolution.application;

import com.openlab.qualitos.quality.dmaic.resolution.domain.ActionLine;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ActionNature;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ActionStatus;
import com.openlab.qualitos.quality.dmaic.resolution.domain.AnswerType;
import com.openlab.qualitos.quality.dmaic.resolution.domain.DefineTopic;
import com.openlab.qualitos.quality.dmaic.resolution.domain.FailureType;
import com.openlab.qualitos.quality.dmaic.resolution.domain.Person;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionContent;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionNotFoundException;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionSettings;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionSheet;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionValidationException;
import com.openlab.qualitos.quality.dmaic.resolution.domain.SeverityLevel;
import com.openlab.qualitos.quality.dmaic.resolution.domain.SheetPhoto;
import com.openlab.qualitos.quality.dmaic.resolution.domain.SheetQuestion;
import com.openlab.qualitos.quality.dmaic.resolution.domain.SheetSection;
import com.openlab.qualitos.quality.dmaic.resolution.domain.WhyBranch;
import com.openlab.qualitos.quality.dmaic.resolution.domain.WhyChain;
import com.openlab.qualitos.quality.nonconformity.storage.StorageDisabledException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Le service de la fiche de résolution, sur des ports en mémoire : le projet
 * est lu dans le tenant du jeton, la fiche se vérifie contre le paramétrage du
 * client, les photos passent les gardes du binaire, et chaque écriture laisse
 * sa trace.
 */
class ResolutionServiceTest {

    static final UUID TENANT = UUID.randomUUID();
    static final UUID AUTRE_TENANT = UUID.randomUUID();
    static final UUID ACTEUR = UUID.randomUUID();
    static final UUID PROJET = UUID.randomUUID();
    static final UUID ISHIKAWA = UUID.randomUUID();
    static final Instant NOW = Instant.parse("2026-10-24T09:00:00Z");
    static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2};

    FakeSheets sheets;
    FakeProjects projets;
    FakeSettings settings;
    FakePhotos photos;
    FakeStorage storage;
    /** Le jour ou le projet a ete cree : il sert de date d'ouverture par defaut. */
    static final LocalDate CREATION = LocalDate.of(2026, 9, 15);

    /** La cause de premier niveau dont découle la sous-cause de la fixture. */
    static final UUID CAUSE_OUTIL = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    /** Une autre cause de premier niveau, créée APRÈS la première et AVANT sa sous-cause. */
    static final UUID CAUSE_INSTRUCTION = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
    /** La sous-cause : elle répond à « Outil usé », et vient en dernier. */
    static final UUID SOUS_CAUSE_HABILITATION = UUID.fromString("00000000-0000-0000-0000-0000000000a3");

    /**
     * Ce que le port des diagrammes livre : l'arête attendue par le rapport.
     *
     * <p>L'ordre est celui de la SOURCE — catégorie, puis date de création — et
     * non celui de l'arbre : la sous-cause d'« Outil usé » a été créée après
     * « Instruction pas claire », elle arrive donc en dernier, séparée de sa
     * parente. Une fixture qui les livrerait déjà voisines ne dirait rien du
     * reclassement, et passerait aussi bien sans lui.
     *
     * <p>Sa catégorie en base est « Main-d'œuvre », différente de celle de sa
     * parente : c'est volontaire, le rapport doit la ranger sous la branche de
     * sa parente et non sous la sienne.
     */
    ResolutionPorts.CauseTree arbre = new ResolutionPorts.CauseTree("Carters fissurés",
            List.of("Méthodes", "Main-d'œuvre", "Machines", "Matières", "Mesures", "Milieu"),
            List.of(new ResolutionPorts.CauseLine(CAUSE_OUTIL, null, "Machines", "Outil usé"),
                    new ResolutionPorts.CauseLine(CAUSE_INSTRUCTION, null, "Méthodes",
                            "Instruction pas claire"),
                    new ResolutionPorts.CauseLine(SOUS_CAUSE_HABILITATION, CAUSE_OUTIL,
                            "Main-d'œuvre", "L'habilitation de l'intérimaire n'est pas vérifiée")));

    List<String> journal;
    Map<UUID, ResolutionPorts.CapaState> dossiers;
    ClaimReport[] rendu;
    UUID tenantCourant;
    ResolutionService service;

    @BeforeEach
    void setUp() {
        sheets = new FakeSheets();
        settings = new FakeSettings();
        photos = new FakePhotos();
        storage = new FakeStorage();
        journal = new ArrayList<>();
        dossiers = new HashMap<>();
        rendu = new ClaimReport[1];
        tenantCourant = TENANT;
        ResolutionPorts.Context context = new ResolutionPorts.Context() {
            @Override public UUID requireTenantId() { return tenantCourant; }
            @Override public UUID requireActorId() { return ACTEUR; }
        };
        projets = new FakeProjects();
        ResolutionPorts.Ishikawas ishikawas = new ResolutionPorts.Ishikawas() {
            @Override
            public boolean exists(UUID t, UUID id) {
                return t.equals(TENANT) && id.equals(ISHIKAWA);
            }

            @Override
            public Optional<ResolutionPorts.CauseTree> tree(UUID t, UUID id) {
                return exists(t, id) ? Optional.of(arbre) : Optional.empty();
            }
        };
        ResolutionPorts.Audit audit = new ResolutionPorts.Audit() {
            @Override public void sheetSaved(ResolutionSheet s, UUID a) { journal.add("saved"); }
            @Override public void settingsReplaced(UUID t, ResolutionSettings s, UUID a) { journal.add("settings"); }
            @Override public void settingsReset(UUID t, UUID a) { journal.add("reset"); }
            @Override public void photoAdded(SheetPhoto p, UUID a) { journal.add("photo+" + p.slot()); }
            @Override public void photoRemoved(SheetPhoto p, UUID a) { journal.add("photo-" + p.slot()); }
        };
        ResolutionPorts.Capas capas = (t, ids) -> {
            Map<UUID, ResolutionPorts.CapaState> etats = new HashMap<>();
            for (UUID id : ids) {
                ResolutionPorts.CapaState etat = dossiers.get(id);
                if (etat != null) {
                    etats.put(id, etat);
                }
            }
            return etats;
        };
        service = new ResolutionService(context, projets, sheets, settings, photos, storage, ishikawas,
                capas, audit,
                r -> {
                    rendu[0] = r;
                    return new byte[]{'%', 'P', 'D', 'F'};
                }, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    static ResolutionContent contenu(Map<String, String> answers) {
        return new ResolutionContent("Acme", "CL-7", new Person(ACTEUR, "Alice"), List.of(), LocalDate.of(2026, 10, 1),
                null, 1, "V10", "Fissure", answers, "Mesures", "Tri", "Outil", "Nouvel outil", "Contrôle",
                List.of(), List.of(new ActionLine(null, "Changer", null, ActionStatus.OPEN, null, null, 0, null)),
                null);
    }

    // ---------- paramétrage ----------

    @Test
    void sansReglageLaPlateformeProposeLeClasseur() {
        ResolutionDto.SettingsView v = service.settings();
        assertThat(v.defaults()).isTrue();
        assertThat(v.questions()).hasSize(48);
    }

    @Test
    void lAdministrateurRemplaceEtRendLeParametrage() {
        ResolutionDto.SettingsView v = service.replaceSettings(
                List.of(new SheetQuestion("q1", SheetSection.MEASURE, null, "Mesuré ?", AnswerType.YES_NO)),
                List.of(new FailureType("X1", "Rayure")), List.of(new SeverityLevel(1, "Haute")));

        assertThat(v.defaults()).isFalse();
        assertThat(v.questions().get(0).code()).isEqualTo("Q1");
        assertThat(service.settings().failureTypes()).extracting(FailureType::code).containsExactly("X1");
        assertThat(settings.actor).isEqualTo(ACTEUR);

        assertThat(service.resetSettings().defaults()).isTrue();
        assertThat(service.settings().defaults()).isTrue();
        assertThat(journal).containsExactly("settings", "reset");
    }

    // ---------- fiche ----------

    @Test
    void uneFicheJamaisEnregistreeSeLitViergeSansRienEcrire() {
        ResolutionDto.SheetView v = service.sheet(PROJET);

        assertThat(v.saved()).isFalse();
        assertThat(v.projectTitle()).isEqualTo("Fissures carter");
        assertThat(v.problemStatement()).isEqualTo("Carters fissurés");
        // Vierge, SAUF la date d'ouverture : elle vient du projet, et se constate
        // plutot qu'elle ne se saisit. Rien n'est ecrit pour autant.
        assertThat(v.content().openedOn()).isEqualTo(CREATION);
        assertThat(v.content()).usingRecursiveComparison().ignoringFields("openedOn")
                .isEqualTo(ResolutionContent.empty());
        assertThat(v.settings().defaults()).isTrue();
        assertThat(sheets.store).isEmpty();
        assertThat(journal).isEmpty();
    }

    @Test
    void unProjetDUnAutreClientNExistePas() {
        tenantCourant = AUTRE_TENANT;
        assertThatThrownBy(() -> service.sheet(PROJET)).isInstanceOf(ResolutionNotFoundException.class);
        assertThatThrownBy(() -> service.save(PROJET, contenu(Map.of())))
                .isInstanceOf(ResolutionNotFoundException.class);
        assertThatThrownBy(() -> service.claimReport(PROJET)).isInstanceOf(ResolutionNotFoundException.class);
        assertThat(sheets.store).isEmpty();
    }

    @Test
    void enregistrerCreePuisRemplaceLaFiche() {
        ResolutionDto.SheetView v = service.save(PROJET, contenu(Map.of("DEF-04", "YES")));

        assertThat(v.saved()).isTrue();
        assertThat(v.content().answers()).containsEntry("DEF-04", "YES");
        assertThat(v.updatedAt()).isEqualTo(NOW);
        assertThat(sheets.store).hasSize(1);
        UUID id = sheets.store.values().iterator().next().getId();

        service.save(PROJET, contenu(Map.of("DEF-04", "NO")));

        assertThat(sheets.store).hasSize(1);
        assertThat(sheets.store.values().iterator().next().getId()).isEqualTo(id);
        assertThat(service.sheet(PROJET).content().answers()).containsEntry("DEF-04", "NO");
        assertThat(journal).containsExactly("saved", "saved");
    }

    @Test
    void lesReponsesAuxQuestionsRetireesNeSontPasRendues() {
        service.save(PROJET, contenu(Map.of("DEF-04", "YES", "MES-02", "Cpk 1,33")));
        service.replaceSettings(
                List.of(new SheetQuestion("MES-02", SheetSection.MEASURE, null, "Performance ?", AnswerType.TEXT)),
                List.of(new FailureType("V10", "Fissure")), List.of(new SeverityLevel(1, "Haute")));

        assertThat(service.sheet(PROJET).content().answers()).containsOnly(Map.entry("MES-02", "Cpk 1,33"));
        assertThat(sheets.store.values().iterator().next().getContent().answers()).containsKey("DEF-04");
    }

    @Test
    void unIshikawaLieDoitExisterChezLeClient() {
        ResolutionContent avecIshikawa = new ResolutionContent(null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, UUID.randomUUID());
        assertThatThrownBy(() -> service.save(PROJET, avecIshikawa)).isInstanceOf(ResolutionValidationException.class)
                .hasMessageContaining("Ishikawa");

        ResolutionContent bon = new ResolutionContent(null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, ISHIKAWA);
        assertThat(service.save(PROJET, bon).content().ishikawaId()).isEqualTo(ISHIKAWA);
    }

    // ---------- photos ----------

    @Test
    void unePhotoVerseeEstStockeeSousUneCleDuClient() {
        ResolutionDto.PhotoView v = service.uploadPhoto(PROJET, 3, "IMAGE/PNG ", PNG, " Vue de face ");

        assertThat(v.slot()).isEqualTo(3);
        assertThat(v.contentType()).isEqualTo("image/png");
        assertThat(v.remark()).isEqualTo("Vue de face");
        assertThat(v.url()).startsWith("https://storage.test/tenants/" + TENANT + "/dmaic/" + PROJET + "/");
        assertThat(v.url()).endsWith(".png");
        assertThat(storage.objects).hasSize(1);
        assertThat(service.sheet(PROJET).photos()).extracting(ResolutionDto.PhotoView::slot).containsExactly(3);
        assertThat(journal).containsExactly("photo+3");
    }

    @Test
    void verserSurUnEmplacementOccupeRemplaceLaPhoto() {
        service.uploadPhoto(PROJET, 1, "image/png", PNG, null);
        String ancienne = storage.objects.keySet().iterator().next();

        service.uploadPhoto(PROJET, 1, "image/png", PNG, "Nouvelle");

        assertThat(storage.objects).hasSize(1).doesNotContainKey(ancienne);
        assertThat(photos.rows).hasSize(1);
        assertThat(journal).containsExactly("photo+1", "photo-1", "photo+1");
    }

    @Test
    void lesGardesDuBinaireSAppliquent() {
        assertThatThrownBy(() -> service.uploadPhoto(PROJET, 1, "image/png", new byte[0], null))
                .isInstanceOf(ResolutionValidationException.class);
        assertThatThrownBy(() -> service.uploadPhoto(PROJET, 1, "image/png", null, null))
                .isInstanceOf(ResolutionValidationException.class);
        assertThatThrownBy(() -> service.uploadPhoto(PROJET, 1, "image/png",
                new byte[(int) SheetPhoto.MAX_SIZE_BYTES + 1], null)).isInstanceOf(ResolutionValidationException.class);
        assertThatThrownBy(() -> service.uploadPhoto(PROJET, 1, "application/pdf", PNG, null))
                .isInstanceOf(ResolutionValidationException.class).hasMessageContaining("JPEG");
        assertThatThrownBy(() -> service.uploadPhoto(PROJET, 1, "image/jpeg", PNG, null))
                .isInstanceOf(ResolutionValidationException.class).hasMessageContaining("does not match");
        assertThatThrownBy(() -> service.uploadPhoto(PROJET, 9, "image/png", PNG, null))
                .isInstanceOf(ResolutionValidationException.class);
        assertThat(storage.objects).isEmpty();
        assertThat(photos.rows).isEmpty();
    }

    @Test
    void laRemarqueSeCorrigeEtLaPhotoSeRetire() {
        service.uploadPhoto(PROJET, 2, "image/png", PNG, null);

        assertThat(service.updateRemark(PROJET, 2, " Bavure ").remark()).isEqualTo("Bavure");
        service.deletePhoto(PROJET, 2);

        assertThat(photos.rows).isEmpty();
        assertThat(storage.objects).isEmpty();
        assertThatThrownBy(() -> service.deletePhoto(PROJET, 2)).isInstanceOf(ResolutionNotFoundException.class);
        assertThatThrownBy(() -> service.updateRemark(PROJET, 2, "x")).isInstanceOf(ResolutionNotFoundException.class);
    }

    @Test
    void stockageEteintLaFicheResteLisibleEtLaPhotoEstRefusee() {
        service.uploadPhoto(PROJET, 1, "image/png", PNG, null);
        storage.on = false;

        assertThat(service.sheet(PROJET).photos()).isEmpty();
        assertThatThrownBy(() -> service.uploadPhoto(PROJET, 2, "image/png", PNG, null))
                .isInstanceOf(StorageDisabledException.class);
    }

    // ---------- rapport client ----------

    @Test
    void leRapportClientReprendLaFicheEtLeProjet() {
        Map<String, String> answers = new HashMap<>();
        answers.put("DEF-01", "Fissure à la base");
        answers.put("DEF-04", "YES");
        answers.put("DEF-12", "UNKNOWN");
        answers.put("MES-01", "NO");
        answers.put("CON-04", "Confiner le stock");
        answers.put("CTL-05", "Audit mensuel du taux de rebut");
        service.save(PROJET, contenu(answers));

        byte[] pdf = service.claimReport(PROJET);

        assertThat(pdf).startsWith('%', 'P', 'D', 'F');
        ClaimReport r = rendu[0];
        assertThat(r.clientName()).isEqualTo("Acme");
        assertThat(r.projectName()).isEqualTo("Fissures carter");
        assertThat(r.ownerName()).isEqualTo("Alice");
        assertThat(r.severity()).isEqualTo("1 - Sévère");
        assertThat(r.failureType()).startsWith("V10 - Defect - Linear");
        // Sans choix, TOUTES les questions du catalogue paraissent, étape par étape.
        assertThat(r.steps()).extracting(ClaimReport.Step::title)
                .containsExactly("D : Définir — étape 1", "M : Mesurer — étape 2",
                        "A : Analyser — étape 3", "I : Améliorer — étape 4",
                        "C : Contrôler — étape 5");
        assertThat(reponses(r, "D : Définir — étape 1")).hasSize(14);
        assertThat(reponse(r, "Quel est le problème et comment a-t-il été identifié ?"))
                .isEqualTo("Fissure à la base");
        assertThat(reponse(r, "Avons-nous des preuves matérielles du problème ?")).isEqualTo("Oui");
        assertThat(reponse(r, "Quel est le plan d'action temporaire pour contenir le problème ?"))
                .isEqualTo("Confiner le stock");
        assertThat(reponse(r, "Décrivez les meilleures solutions sélectionnées.")).isNull();
        assertThat(prose(r, "Mesures conservatoires")).isEqualTo("Tri");
        assertThat(prose(r, "Solutions retenues")).isEqualTo("Nouvel outil");
        assertThat(prose(r, "Cause racine")).isEqualTo("Outil");
        assertThat(actions(r, "Plan d'actions (dossiers CAPA)"))
                .extracting(ClaimReport.Action::action, ClaimReport.Action::status)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Changer", "Ouverte"));
        assertThat(figures(r, "Diagramme d'Ishikawa")).isEmpty();
    }

    /** Le libellé de la troisième question de « Définir » porte sur le PRODUIT, pas sur le problème. */
    @Test
    void laTroisiemeQuestionDeDefinirDemandeLeProduit() {
        service.claimReport(PROJET);

        assertThat(reponses(rendu[0], "D : Définir — étape 1"))
                .extracting(ClaimReport.Answer::question)
                .contains("Quel est le produit concerné (n° de pièce, de lot, etc.) ?");
    }

    // ---------- rapport client : les questions écartées ----------

    @Test
    void uneQuestionEcarteeNeParaitPasEtLesAutresGardentLeurOrdre() {
        service.claimReport(PROJET, Set.of("DEF-02", "CTL-05"));

        ClaimReport r = rendu[0];
        assertThat(reponses(r, "D : Définir — étape 1")).hasSize(13)
                .extracting(ClaimReport.Answer::question)
                .doesNotContain("Quel est l'impact du problème ?")
                .startsWith("Quel est le problème et comment a-t-il été identifié ?");
        assertThat(reponses(r, "C : Contrôler — étape 5")).hasSize(11);
        assertThat(reponses(r, "M : Mesurer — étape 2")).hasSize(3);
    }

    @Test
    void unCodeInconnuEstIgnore() {
        service.claimReport(PROJET, Set.of("XYZ-99"));

        assertThat(reponses(rendu[0], "D : Définir — étape 1")).hasSize(14);
    }

    @Test
    void sansChoixLeRapportEstCeluiDAvant() {
        service.claimReport(PROJET);
        List<ClaimReport.Step> avant = rendu[0].steps();

        service.claimReport(PROJET, Set.of());

        assertThat(rendu[0].steps()).isEqualTo(avant);
    }

    /**
     * Une étape dont on écarte toutes les questions n'en garde PAS le bloc :
     * vide, il s'imprimerait « Non renseigné », ce qui n'est pas ce que
     * l'utilisateur a voulu dire.
     */
    @Test
    void uneEtapeVideeDeSesQuestionsPerdLeBlocMaisGardeLeReste() {
        service.save(PROJET, contenu(new HashMap<>()));
        Set<String> mesures = Set.of("MES-01", "MES-02", "MES-03");

        service.claimReport(PROJET, mesures);

        ClaimReport.Step mesurer = rendu[0].steps().get(1);
        assertThat(mesurer.title()).isEqualTo("M : Mesurer — étape 2");
        assertThat(mesurer.blocks()).noneMatch(ClaimReport.Questions.class::isInstance);
        assertThat(prose(rendu[0], "Synthèse des mesures")).isEqualTo("Mesures");

        List<String> definir = service.settings().questions().stream()
                .filter(q -> q.section() == SheetSection.DEFINE).map(SheetQuestion::code).toList();
        service.claimReport(PROJET, new java.util.HashSet<>(definir));
        assertThat(rendu[0].steps().get(0).blocks()).isEmpty();
    }

    /** Une étape que le CATALOGUE laisse sans question garde son bloc, comme avant. */
    @Test
    void uneEtapeSansQuestionAuCatalogueGardeSonBloc() {
        service.replaceSettings(
                List.of(new SheetQuestion("q1", SheetSection.MEASURE, null, "Mesuré ?", AnswerType.YES_NO)),
                List.of(new FailureType("X1", "Rayure")), List.of(new SeverityLevel(1, "Haute")));

        service.claimReport(PROJET, Set.of("Q1"));

        assertThat(rendu[0].steps().get(0).blocks()).singleElement()
                .isInstanceOfSatisfying(ClaimReport.Questions.class, q -> assertThat(q.answers()).isEmpty());
        assertThat(rendu[0].steps().get(1).blocks()).noneMatch(ClaimReport.Questions.class::isInstance);
    }

    @Test
    void uneListeDExclusionPlusLongueQueLeCatalogueEstRefusee() {
        Set<String> trop = new java.util.HashSet<>();
        for (int i = 0; i <= ResolutionSettings.MAX_QUESTIONS; i++) {
            trop.add("Q" + i);
        }

        assertThatThrownBy(() -> service.claimReport(PROJET, trop))
                .isInstanceOf(ResolutionValidationException.class);
        assertThat(rendu[0]).isNull();
    }

    /**
     * LE DOSSIER DECIDE. Une action close depuis le module CAPA laissait la
     * ligne de la fiche sur son dernier etat enregistre -- « Ouverte », à 0 %,
     * sans date de cloture -- et le rapport client l'imprimait tel quel.
     */
    @Test
    void uneActionCloseDansSonDossierSortCloseAuRapport() {
        UUID capa = UUID.randomUUID();
        service.save(PROJET, avecAction(new ActionLine(CREATION, "Changer", null, ActionStatus.OPEN,
                LocalDate.of(2026, 11, 2), null, 0, null, capa)));
        dossiers.put(capa, new ResolutionPorts.CapaState(ActionStatus.CLOSED, true, LocalDate.of(2026, 11, 20)));

        service.claimReport(PROJET);

        assertThat(actions(rendu[0], "Plan d'actions (dossiers CAPA)"))
                .extracting(ClaimReport.Action::status, ClaimReport.Action::percent,
                        ClaimReport.Action::doneOn)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Clôturée", 100,
                        LocalDate.of(2026, 11, 20)));
    }

    /**
     * UNE LIGNE SANS NATURE LA PREND À SON DOSSIER. La fiche la perdait à
     * l'enregistrement : ces lignes sortaient « Corrective » au rapport client
     * même quand leur dossier était préventif.
     */
    @Test
    void uneLigneSansNatureLaPrendASonDossier() {
        UUID capa = UUID.randomUUID();
        service.save(PROJET, avecAction(new ActionLine(CREATION, "Prévenir", null, ActionStatus.OPEN,
                null, null, 0, null, capa, false, null, null)));
        dossiers.put(capa, new ResolutionPorts.CapaState(ActionStatus.CLOSED, true, null,
                ActionNature.PREVENTIVE));

        service.claimReport(PROJET);

        assertThat(actions(rendu[0], "Plan d'actions (dossiers CAPA)"))
                .extracting(ClaimReport.Action::type)
                .containsExactly("Préventive");
    }

    /**
     * La nature recopiée par la ligne reste la sienne, même si le dossier a été
     * requalifié depuis : le rapport client doit rester ce qu'il était.
     */
    @Test
    void laNatureRecopieeParLaLigneResteLaSienne() {
        UUID capa = UUID.randomUUID();
        service.save(PROJET, avecAction(new ActionLine(CREATION, "Prévenir", null, ActionStatus.OPEN,
                null, null, 0, null, capa, false, ActionNature.PREVENTIVE, null)));
        dossiers.put(capa, new ResolutionPorts.CapaState(ActionStatus.OPEN, false, null,
                ActionNature.CORRECTIVE));

        service.claimReport(PROJET);

        assertThat(actions(rendu[0], "Plan d'actions (dossiers CAPA)"))
                .extracting(ClaimReport.Action::type)
                .containsExactly("Préventive");
    }

    /** Une ligne sans dossier garde le statut qu'elle porte : rien à quoi s'aligner. */
    @Test
    void uneLigneSansDossierGardeSonStatut() {
        service.save(PROJET, avecAction(new ActionLine(CREATION, "Changer", null, ActionStatus.IN_PROGRESS,
                null, null, 40, null)));

        service.claimReport(PROJET);

        assertThat(actions(rendu[0], "Plan d'actions (dossiers CAPA)"))
                .extracting(ClaimReport.Action::status, ClaimReport.Action::percent)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("En cours", 40));
    }

    /** Un dossier qui n'est pas clos ne force ni les 100 % ni la date de clôture. */
    @Test
    void unDossierEnCoursNeForcePasLAchevement() {
        UUID capa = UUID.randomUUID();
        service.save(PROJET, avecAction(new ActionLine(CREATION, "Changer", null, ActionStatus.OPEN,
                null, null, 30, null, capa)));
        dossiers.put(capa, new ResolutionPorts.CapaState(ActionStatus.IN_REVIEW, false, null));

        service.claimReport(PROJET);

        assertThat(actions(rendu[0], "Plan d'actions (dossiers CAPA)"))
                .extracting(ClaimReport.Action::status, ClaimReport.Action::percent,
                        ClaimReport.Action::doneOn)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("En revue", 30, null));
    }

    /**
     * Une action close dont le dossier ne dit pas QUAND garde la date deja
     * inscrite : mieux vaut celle que la fiche connaît qu'une case vide.
     */
    @Test
    void uneActionCloseSansDateDeDossierGardeLaSienne() {
        UUID capa = UUID.randomUUID();
        service.save(PROJET, avecAction(new ActionLine(CREATION, "Changer", null, ActionStatus.OPEN,
                null, LocalDate.of(2026, 10, 5), 0, null, capa)));
        dossiers.put(capa, new ResolutionPorts.CapaState(ActionStatus.CLOSED, true, null));

        service.claimReport(PROJET);

        assertThat(actions(rendu[0], "Plan d'actions (dossiers CAPA)"))
                .extracting(ClaimReport.Action::doneOn)
                .containsExactly(LocalDate.of(2026, 10, 5));
    }

    /**
     * La date de creation du PROJET tient lieu de date d'ouverture tant que la
     * fiche n'en porte pas : elle se constate, elle ne se saisit pas.
     */
    @Test
    void laDateDOuvertureVientDuProjetQuandLaFicheNEnAPas() {
        service.claimReport(PROJET);

        assertThat(rendu[0].openedOn()).isEqualTo(CREATION);
    }

    /** Une date d'ouverture saisie l'emporte sur celle du projet. */
    @Test
    void uneDateDOuvertureSaisieResteCelleQuiSort() {
        service.save(PROJET, contenu(Map.of()));

        service.claimReport(PROJET);

        assertThat(rendu[0].openedOn()).isEqualTo(LocalDate.of(2026, 10, 1));
    }

    /** Les études rattachées ne paraissent que COCHÉES. */
    @Test
    void lesEtudesNeParaissentQueCochees() {
        service.claimReport(PROJET);
        assertThat(coches(rendu[0], "Études rattachées")).isNull();

        ResolutionContent c = contenu(Map.of());
        service.save(PROJET, new ResolutionContent(c.clientName(), c.claimNumber(), c.problemOwner(), c.team(),
                c.openedOn(), c.closedOn(), c.severity(), c.failureTypeCode(), c.customerSymptoms(),
                c.answers(), c.measureSummary(), c.containmentMeasures(), c.rootCause(),
                c.retainedSolutions(), c.surveillancePlan(), c.whys(), c.actions(), c.ishikawaId(),
                false, true, true));

        service.claimReport(PROJET);

        assertThat(coches(rendu[0], "Études rattachées"))
                .containsExactly("Étude Cp/Cpk et carte de contrôle", "Gage R&R");
    }

    @Test
    void leRapportDUneFicheViergeSortQuandMeme() {
        service.claimReport(PROJET);

        assertThat(rendu[0].clientName()).isNull();
        assertThat(rendu[0].severity()).isNull();
        assertThat(rendu[0].failureType()).isNull();
        assertThat(rendu[0].ownerName()).isNull();
        assertThat(reponses(rendu[0], "D : Définir — étape 1"))
                .isNotEmpty()
                .allSatisfy(a -> assertThat(a.answer()).isNull());
        assertThat(figures(rendu[0], "5 pourquoi")).isEmpty();
    }

    @Test
    void unCodeRetireDuCatalogueResteLisibleDansLeRapport() {
        service.save(PROJET, contenu(Map.of()));
        service.replaceSettings(List.of(new SheetQuestion("A", SheetSection.MEASURE, null, "?", AnswerType.TEXT)),
                List.of(), List.of(new SeverityLevel(2, "Moyenne")));

        service.claimReport(PROJET);

        assertThat(rendu[0].severity()).isEqualTo("1");
        assertThat(rendu[0].failureType()).isEqualTo("V10");
    }

    @Test
    void lesCodesDeListeSeLisentEnClair() {
        assertThat(ResolutionService.readable(AnswerType.TEXT, "YES")).isEqualTo("YES");
        assertThat(ResolutionService.readable(AnswerType.YES_NO, "NO")).isEqualTo("Non");
        assertThat(ResolutionService.readable(AnswerType.YES_NO_NA, "NA")).isEqualTo("Sans objet");
        assertThat(ResolutionService.readable(AnswerType.YES_NO, "AUTRE")).isEqualTo("AUTRE");
    }

    /**
     * L'ISHIKAWA SORT EN SCHÉMA : une branche par catégorie, les causes dans
     * l'ordre du diagramme, l'énoncé en tête. En lignes de texte, le lecteur ne
     * voyait plus quelle famille de causes était la plus chargée.
     */
    @Test
    void leDiagrammeDIshikawaSortEnSchema() {
        service.save(PROJET, avecIshikawa(ISHIKAWA));

        service.claimReport(PROJET);

        assertThat(figures(rendu[0], "Diagramme d'Ishikawa")).singleElement()
                .satisfies(f -> {
                    assertThat(f.kind()).isEqualTo(ClaimReport.FigureKind.FISHBONE);
                    assertThat(f.caption()).isEqualTo("Carters fissurés");
                    assertThat(f.nodes()).extracting(ClaimReport.Node::group, ClaimReport.Node::label,
                                    ClaimReport.Node::depth)
                            .containsExactly(
                                    org.assertj.core.groups.Tuple.tuple("Machines", "Outil usé", 1),
                                    org.assertj.core.groups.Tuple.tuple("Machines",
                                            "L'habilitation de l'intérimaire n'est pas vérifiée", 2),
                                    org.assertj.core.groups.Tuple.tuple("Méthodes",
                                            "Instruction pas claire", 1));
                });
    }

    /**
     * UNE SOUS-CAUSE PREND LE RANG 2, ET SUIT SA PARENTE.
     *
     * <p>C'est le défaut constaté en recette : toutes les causes partaient au
     * rang 1, et « l'habilitation de l'intérimaire » se dessinait en sœur de la
     * cause dont elle découle. Sur un rapport client, l'arête affirmait alors
     * une piste indépendante là où il y avait une réponse.
     *
     * <p>Le banc vérifie les DEUX choses que le reclassement décide, car l'une
     * sans l'autre ne sert à rien : le RANG, et l'ORDRE. La fixture livre la
     * sous-cause en dernier, après une autre cause de premier niveau — c'est
     * l'ordre de la source, catégorie puis date de création.
     */
    @Test
    void uneSousCausePrendLeRangDeuxEtSuitSaParente() {
        service.save(PROJET, avecIshikawa(ISHIKAWA));

        service.claimReport(PROJET);

        List<ClaimReport.Node> noeuds = figures(rendu[0], "Diagramme d'Ishikawa").get(0).nodes();
        assertThat(noeuds).extracting(ClaimReport.Node::label, ClaimReport.Node::depth)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Outil usé", 1),
                        org.assertj.core.groups.Tuple.tuple(
                                "L'habilitation de l'intérimaire n'est pas vérifiée", 2),
                        org.assertj.core.groups.Tuple.tuple("Instruction pas claire", 1));
    }

    /**
     * LA FIGURE ANNONCE SES BRANCHES, et le tracé peut donc garder les familles
     * vides.
     *
     * <p>Déduites des seules causes, deux familles du 6M sans cause
     * disparaîtraient du schéma, et une famille explorée sans résultat se
     * confondrait avec une famille jamais ouverte. La fixture ne renseigne que
     * « Machines » et « Méthodes » ; les six familles doivent tout de même
     * être annoncées, dans l'ordre de la méthode.
     */
    @Test
    void laFigureAnnonceToutesLesBranchesDuMode() {
        service.save(PROJET, avecIshikawa(ISHIKAWA));

        service.claimReport(PROJET);

        assertThat(figures(rendu[0], "Diagramme d'Ishikawa").get(0).branches())
                .containsExactly("Méthodes", "Main-d'œuvre", "Machines", "Matières", "Mesures",
                        "Milieu");
    }

    /**
     * UNE SOUS-CAUSE RESTE SOUS LA BRANCHE DE SA PARENTE, et non sous la sienne.
     *
     * <p>Une sous-cause porte sa propre catégorie en base — celle de la fixture
     * est « Main-d'œuvre » alors que sa parente est « Machines ». Suivre cette
     * catégorie ferait sauter la sous-cause sur une autre branche de l'arête, où
     * plus rien ne la rattacherait à ce à quoi elle répond : elle y apparaîtrait
     * en retrait sous une cause qui ne la concerne pas.
     */
    @Test
    void uneSousCauseResteSousLaBrancheDeSaParente() {
        service.save(PROJET, avecIshikawa(ISHIKAWA));

        service.claimReport(PROJET);

        assertThat(figures(rendu[0], "Diagramme d'Ishikawa").get(0).nodes())
                .filteredOn(n -> n.depth() == 2)
                .singleElement()
                .satisfies(n -> assertThat(n.group()).isEqualTo("Machines"));
    }

    /**
     * UNE CAUSE NE DISPARAÎT JAMAIS DU RAPPORT, quelles que soient les données.
     *
     * <p>Deux cas tordus, et un seul exigence : tout ce qui a été relevé paraît.
     * Une sous-cause dont la parente n'est pas dans la liste remonte au premier
     * niveau plutôt que d'être perdue ; une parenté qui boucle s'arrête au
     * premier nœud déjà vu plutôt que de faire tourner le rendu sans fin. Un
     * rapport client qui perd une cause en silence est le pire aboutissement —
     * personne ne le voit, et il engage l'entreprise.
     */
    @Test
    void uneCauseNeDisparaitJamaisDuRapport() {
        UUID absente = UUID.fromString("00000000-0000-0000-0000-0000000000b9");
        List<ClaimReport.Node> orpheline = ResolutionService.fishboneNodes(List.of(
                new ResolutionPorts.CauseLine(CAUSE_OUTIL, absente, "Machines", "Parente absente")));
        assertThat(orpheline).extracting(ClaimReport.Node::label, ClaimReport.Node::depth)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Parente absente", 1));

        UUID a = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
        UUID b = UUID.fromString("00000000-0000-0000-0000-0000000000c2");
        List<ClaimReport.Node> boucle = ResolutionService.fishboneNodes(List.of(
                new ResolutionPorts.CauseLine(a, b, "Machines", "A"),
                new ResolutionPorts.CauseLine(b, a, "Machines", "B")));
        assertThat(boucle).extracting(ClaimReport.Node::label).containsExactly("A", "B");
    }

    /** Sans diagramme lié, le bloc reste, vide : le client doit voir ce qui manque. */
    @Test
    void sansDiagrammeLieLeBlocResteVide() {
        service.save(PROJET, contenu(Map.of()));

        service.claimReport(PROJET);

        assertThat(figures(rendu[0], "Diagramme d'Ishikawa")).isEmpty();
    }

    /**
     * LA DESCENTE DES 5 POURQUOI SORT EN SCHÉMA : le constat ouvre, les pourquoi
     * descendent dans leur rang, la cause racine conclut, l'action ferme.
     */
    @Test
    void lesCinqPourquoiSortentEnSchema() {
        service.save(PROJET, avecPourquoi(new WhyChain(WhyBranch.OCCURRENCE, "Bavure",
                List.of("Outil usé", "", "Pas de compteur"), true, "Poser un compteur")));

        service.claimReport(PROJET);

        assertThat(figures(rendu[0], "5 pourquoi")).singleElement().satisfies(f -> {
            assertThat(f.kind()).isEqualTo(ClaimReport.FigureKind.WHY_CHAIN);
            assertThat(f.caption()).isEqualTo("Pourquoi le problème est-il survenu ?");
            // Le pourquoi laissé vide ne fait pas un barreau : il n'y a rien à y lire.
            assertThat(f.nodes()).extracting(ClaimReport.Node::group, ClaimReport.Node::label,
                            ClaimReport.Node::depth)
                    .containsExactly(
                            org.assertj.core.groups.Tuple.tuple("FACT", "Bavure", 1),
                            org.assertj.core.groups.Tuple.tuple("WHY", "Outil usé", 1),
                            org.assertj.core.groups.Tuple.tuple("ROOT", "Pas de compteur", 2),
                            org.assertj.core.groups.Tuple.tuple("ACTION", "Poser un compteur", 3));
        });
    }

    /**
     * Une chaîne qui n'a PAS conclu à une cause racine ferme son dernier barreau
     * sous « Pourquoi », pas sous « Cause racine » : une descente interrompue et
     * une descente conclue ne se lisent pas pareil.
     */
    @Test
    void uneChaineSansCauseRacineNeConclutPas() {
        service.save(PROJET, avecPourquoi(new WhyChain(WhyBranch.DETECTION, "Non vu",
                List.of("Pas de contrôle"), false, null)));

        service.claimReport(PROJET);

        assertThat(figures(rendu[0], "5 pourquoi")).singleElement().satisfies(f -> {
            assertThat(f.caption()).isEqualTo("Pourquoi n'a-t-il pas été détecté ?");
            assertThat(f.nodes()).extracting(ClaimReport.Node::group)
                    .containsExactly("FACT", "WHY");
        });
    }

    /**
     * Une chaîne sans constat ni pourquoi n'est pas une descente : elle ne sort
     * pas. La fiche refuse déjà de l'enregistrer ; on lit ici la défense du
     * rapport, pour qu'une fiche plus ancienne ne trace pas une échelle vide.
     */
    @Test
    void uneChaineVideNeFaitPasDeSchema() {
        ResolutionContent c = avecPourquoi(new WhyChain(WhyBranch.SYSTEMIC, "  ",
                Arrays.asList("", null), false, null));

        assertThat(ResolutionService.whyFigures(c)).isEmpty();
    }

    /** Un constat seul fait une descente d'un barreau : il y a quelque chose à lire. */
    @Test
    void unConstatSeulFaitUneDescenteDUnBarreau() {
        service.save(PROJET, avecPourquoi(new WhyChain(WhyBranch.SYSTEMIC, "Procédure muette",
                List.of(), false, null)));

        service.claimReport(PROJET);

        assertThat(figures(rendu[0], "5 pourquoi")).singleElement()
                .extracting(ClaimReport.Figure::nodes, org.assertj.core.api.InstanceOfAssertFactories.LIST)
                .singleElement()
                .isEqualTo(new ClaimReport.Node("FACT", "Procédure muette", 1));
    }

    /**
     * L'ACHÈVEMENT JOUE DANS LES DEUX SENS. Une action rouverte gardait ses
     * 100 % et sa date de clôture : le projet se refermait tout seul sur une
     * action redevenue à traiter.
     */
    @Test
    void uneActionRouverteRendSesCentPourCentEtSaDate() {
        UUID capa = UUID.randomUUID();
        service.save(PROJET, avecAction(new ActionLine(CREATION, "Changer", null, ActionStatus.CLOSED,
                null, LocalDate.of(2026, 11, 20), 100, null, capa)));
        dossiers.put(capa, new ResolutionPorts.CapaState(ActionStatus.IN_PROGRESS, false, null));

        service.claimReport(PROJET);

        assertThat(actions(rendu[0], "Plan d'actions (dossiers CAPA)"))
                .extracting(ClaimReport.Action::status, ClaimReport.Action::percent,
                        ClaimReport.Action::doneOn)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("En cours", 0, null));
        // Et le projet ne peut plus se clore : l'action bloque de nouveau.
        assertThat(service.completionBlockers(PROJET)).anySatisfy(
                r -> assertThat(r).contains("Action à 0 %"));
    }

    /**
     * Un dossier REFUSÉ se lit comme clos, mais rien n'a été fait : ni 100 %, ni
     * date de clôture, et le projet reste bloqué.
     */
    @Test
    void unDossierRefuseNeVautPasUneActionFaite() {
        UUID capa = UUID.randomUUID();
        service.save(PROJET, avecAction(new ActionLine(CREATION, "Changer", null, ActionStatus.OPEN,
                null, null, 20, null, capa)));
        dossiers.put(capa, new ResolutionPorts.CapaState(ActionStatus.CLOSED, false, null));

        service.claimReport(PROJET);

        assertThat(actions(rendu[0], "Plan d'actions (dossiers CAPA)"))
                .extracting(ClaimReport.Action::status, ClaimReport.Action::percent,
                        ClaimReport.Action::doneOn)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Clôturée", 20, null));
        assertThat(service.completionBlockers(PROJET)).anySatisfy(
                r -> assertThat(r).contains("Action à 20 %"));
    }

    /**
     * Une action FAITE dont le dossier reste « en revue » vaut 100 % : c'est le
     * cas de l'endiguement, fait alors que l'écart n'est pas encore réglé.
     */
    @Test
    void uneActionFaiteVautCentPourCentMemeDossierEnRevue() {
        UUID capa = UUID.randomUUID();
        service.save(PROJET, avecAction(new ActionLine(CREATION, "Trier", null, ActionStatus.OPEN,
                null, null, 0, null, capa)));
        dossiers.put(capa, new ResolutionPorts.CapaState(ActionStatus.IN_REVIEW, true,
                LocalDate.of(2026, 11, 12)));

        service.claimReport(PROJET);

        assertThat(actions(rendu[0], "Plan d'actions (dossiers CAPA)"))
                .extracting(ClaimReport.Action::status, ClaimReport.Action::percent,
                        ClaimReport.Action::doneOn)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("En revue", 100,
                        LocalDate.of(2026, 11, 12)));
    }

    // ---------- lire le rapport ----------

    /** Tous les blocs du rapport, toutes étapes confondues. */
    static List<ClaimReport.Block> blocs(ClaimReport r) {
        return r.steps().stream().flatMap(e -> e.blocks().stream()).toList();
    }

    /** Les questions d'une étape, par son titre. */
    static List<ClaimReport.Answer> reponses(ClaimReport r, String etape) {
        return r.steps().stream().filter(e -> e.title().equals(etape))
                .flatMap(e -> e.blocks().stream())
                .filter(ClaimReport.Questions.class::isInstance)
                .map(ClaimReport.Questions.class::cast)
                .flatMap(q -> q.answers().stream())
                .toList();
    }

    /** La réponse à une question, par son libellé ; nulle si la question n'a pas été posée. */
    static String reponse(ClaimReport r, String question) {
        return blocs(r).stream().filter(ClaimReport.Questions.class::isInstance)
                .map(ClaimReport.Questions.class::cast)
                .flatMap(q -> q.answers().stream())
                .filter(a -> a.question().equals(question))
                .findFirst().map(ClaimReport.Answer::answer).orElse(null);
    }

    /** Un texte libre, par son intitulé ; nul quand le bloc est absent. */
    static String prose(ClaimReport r, String label) {
        return blocs(r).stream().filter(ClaimReport.Prose.class::isInstance)
                .map(ClaimReport.Prose.class::cast)
                .filter(p -> p.label().equals(label))
                .map(ClaimReport.Prose::text)
                .findFirst().orElse(null);
    }

    /** Un tableau d'actions, par son intitulé. */
    static List<ClaimReport.Action> actions(ClaimReport r, String label) {
        return blocs(r).stream().filter(ClaimReport.Actions.class::isInstance)
                .map(ClaimReport.Actions.class::cast)
                .filter(a -> a.label().equals(label))
                .flatMap(a -> a.lines().stream())
                .toList();
    }

    /** Des schémas, par leur intitulé. */
    static List<ClaimReport.Figure> figures(ClaimReport r, String label) {
        return blocs(r).stream().filter(ClaimReport.Figures.class::isInstance)
                .map(ClaimReport.Figures.class::cast)
                .filter(f -> f.label().equals(label))
                .flatMap(f -> f.figures().stream())
                .toList();
    }

    /** Les cases cochées, par leur intitulé ; nulles quand le bloc est absent. */
    static List<String> coches(ClaimReport r, String label) {
        return blocs(r).stream().filter(ClaimReport.Checks.class::isInstance)
                .map(ClaimReport.Checks.class::cast)
                .filter(c -> c.label().equals(label))
                .map(ClaimReport.Checks::items)
                .findFirst().orElse(null);
    }

    /** La fiche de référence, dont on remplace les chaînes de pourquoi. */
    static ResolutionContent avecPourquoi(WhyChain... chaines) {
        ResolutionContent c = contenu(Map.of());
        return new ResolutionContent(c.clientName(), c.claimNumber(), c.problemOwner(), c.team(),
                c.openedOn(), c.closedOn(), c.severity(), c.failureTypeCode(), c.customerSymptoms(),
                c.answers(), c.measureSummary(), c.containmentMeasures(), c.rootCause(),
                c.retainedSolutions(), c.surveillancePlan(), List.of(chaines), c.actions(), c.ishikawaId());
    }

    /** La fiche de référence, rattachée à un diagramme. */
    static ResolutionContent avecIshikawa(UUID diagramme) {
        ResolutionContent c = contenu(Map.of());
        return new ResolutionContent(c.clientName(), c.claimNumber(), c.problemOwner(), c.team(),
                c.openedOn(), c.closedOn(), c.severity(), c.failureTypeCode(), c.customerSymptoms(),
                c.answers(), c.measureSummary(), c.containmentMeasures(), c.rootCause(),
                c.retainedSolutions(), c.surveillancePlan(), c.whys(), c.actions(), diagramme);
    }

    /** La fiche de référence, dont on remplace la seule ligne d'action. */
    static ResolutionContent avecAction(ActionLine ligne) {
        ResolutionContent c = contenu(Map.of());
        return new ResolutionContent(c.clientName(), c.claimNumber(), c.problemOwner(), c.team(),
                c.openedOn(), c.closedOn(), c.severity(), c.failureTypeCode(), c.customerSymptoms(),
                c.answers(), c.measureSummary(), c.containmentMeasures(), c.rootCause(),
                c.retainedSolutions(), c.surveillancePlan(), c.whys(), List.of(ligne), c.ishikawaId());
    }

    // ---------- ports en mémoire ----------

    /**
     * Le projet, en memoire : il se lit dans son tenant, et la cloture
     * automatique s’y inscrit comme en base — seul un projet encore ACTIVE
     * se clot, et une seule fois.
     */
    static final class FakeProjects implements ResolutionPorts.Projects {
        boolean actif = true;
        int clotures;
        Instant cloturerLe;

        @Override
        public Optional<ResolutionPorts.ProjectHeader> find(UUID tenantId, UUID projectId) {
            return tenantId.equals(TENANT) && projectId.equals(PROJET)
                    ? Optional.of(new ResolutionPorts.ProjectHeader(PROJET, "Fissures carter",
                            "Carters fissurés", CREATION))
                    : Optional.empty();
        }

        @Override
        public boolean completeIfSettled(UUID tenantId, UUID projectId, Instant now) {
            if (!actif) {
                return false;
            }
            actif = false;
            clotures++;
            cloturerLe = now;
            return true;
        }
    }

    static final class FakeSheets implements ResolutionPorts.Sheets {
        final Map<UUID, ResolutionSheet> store = new HashMap<>();

        @Override
        public Optional<ResolutionSheet> findByProject(UUID tenantId, UUID projectId) {
            return store.values().stream()
                    .filter(s -> s.getTenantId().equals(tenantId) && s.getProjectId().equals(projectId)).findFirst();
        }

        @Override
        public ResolutionSheet save(ResolutionSheet s) {
            UUID id = s.getId() == null ? UUID.randomUUID() : s.getId();
            ResolutionSheet saved = new ResolutionSheet(id, s.getTenantId(), s.getProjectId(), s.getContent(),
                    s.getCreatedBy(), s.getCreatedAt(), s.getUpdatedAt());
            store.put(id, saved);
            return saved;
        }
    }

    static final class FakeSettings implements ResolutionPorts.Settings {
        final Map<UUID, ResolutionSettings> store = new HashMap<>();
        UUID actor;

        @Override
        public Optional<ResolutionSettings> find(UUID tenantId) {
            return Optional.ofNullable(store.get(tenantId));
        }

        @Override
        public void save(UUID tenantId, ResolutionSettings s, UUID a, Instant now) {
            store.put(tenantId, s);
            actor = a;
        }

        @Override
        public void reset(UUID tenantId) {
            store.remove(tenantId);
        }
    }

    static final class FakePhotos implements ResolutionPorts.Photos {
        final Map<UUID, SheetPhoto> rows = new HashMap<>();

        @Override
        public List<SheetPhoto> list(UUID tenantId, UUID projectId) {
            return rows.values().stream().filter(p -> p.tenantId().equals(tenantId) && p.projectId().equals(projectId))
                    .toList();
        }

        @Override
        public Optional<SheetPhoto> find(UUID tenantId, UUID projectId, int slot) {
            return list(tenantId, projectId).stream().filter(p -> p.slot() == slot).findFirst();
        }

        @Override
        public SheetPhoto save(SheetPhoto p) {
            UUID id = p.id() == null ? UUID.randomUUID() : p.id();
            SheetPhoto saved = new SheetPhoto(id, p.tenantId(), p.projectId(), p.slot(), p.objectKey(),
                    p.contentType(), p.sizeBytes(), p.remark(), p.createdBy(), p.createdAt());
            rows.put(id, saved);
            return saved;
        }

        @Override
        public void delete(SheetPhoto p) {
            rows.remove(p.id());
        }
    }

    static final class FakeStorage implements ResolutionPorts.PhotoStorage {
        final Map<String, byte[]> objects = new HashMap<>();
        boolean on = true;

        @Override
        public boolean available() {
            return on;
        }

        @Override
        public void put(String key, String contentType, byte[] content) {
            if (!on) {
                throw new StorageDisabledException();
            }
            objects.put(key, content);
        }

        @Override
        public URL presignGet(String key) {
            try {
                return URI.create("https://storage.test/" + key).toURL();
            } catch (MalformedURLException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public void delete(String key) {
            objects.remove(key);
        }
    }

    // ---------- complétude d'une phase ----------

    @Test
    void unePhaseIncompleteDitCeQuiManque() {
        List<String> vide = service.missing(PROJET, List.of(SheetSection.MEASURE));
        // LES TROIS QUESTIONS, ET ELLES SEULES : la « Synthèse des mesures »
        // n'est plus exigée pour avancer. La phase Mesurer se tient par ses
        // relevés, et la synthèse se rédige une fois les mesures acquises --
        // elle restait le seul champ qui fermait la porte sans qu'aucune donnée
        // ne manque.
        assertThat(vide).hasSize(3).doesNotContain("Synthèse des mesures");

        Map<String, String> answers = new HashMap<>();
        answers.put("MES-01", "YES");
        answers.put("MES-02", "Zéro défaut");
        answers.put("MES-03", "2 %");
        service.save(PROJET, contenu(answers));

        assertThat(service.missing(PROJET, List.of(SheetSection.MEASURE))).isEmpty();
        assertThat(service.missing(PROJET, List.of(SheetSection.DEFINE))).hasSize(14);
    }

    /**
     * LA SYNTHESE DES MESURES NE BLOQUE PAS, même vide, même seule.
     *
     * <p>Le banc au-dessus pourrait passer parce que le contenu d'essai la
     * remplit : celui-ci répond aux trois questions et laisse la synthèse
     * BLANCHE, de sorte qu'il tombe si l'exigence revient.
     */
    @Test
    void laSyntheseDesMesuresNEstPasExigee() {
        Map<String, String> answers = new HashMap<>();
        answers.put("MES-01", "YES");
        answers.put("MES-02", "Zéro défaut");
        answers.put("MES-03", "2 %");
        ResolutionContent c = contenu(answers);
        service.save(PROJET, new ResolutionContent(
                c.clientName(), c.claimNumber(), c.problemOwner(), c.team(), c.openedOn(),
                c.closedOn(), c.severity(), c.failureTypeCode(), c.customerSymptoms(), c.answers(),
                null, c.containmentMeasures(), c.rootCause(), c.retainedSolutions(),
                c.surveillancePlan(), c.whys(), c.actions(), c.ishikawaId()));

        assertThat(service.missing(PROJET, List.of(SheetSection.MEASURE))).isEmpty();
    }

    /**
     * NI « SOLUTIONS RETENUES » NI « PLAN DE SURVEILLANCE » NE FERMENT LA PORTE.
     *
     * <p>Le contenu d'essai les remplit : ce banc les laisse BLANCHES, repond a
     * toutes les questions des deux phases, et tombe si l'exigence revient.
     *
     * <p>Ameliorer se tient par son PLAN D'ACTIONS, qui dit deja ce qui est
     * fait, par qui et pour quand ; exiger en plus une redaction libre faisait
     * recopier le plan en prose. Controler porte deja la question « Un plan de
     * surveillance a-t-il ete developpe ? » : un cadre obligatoire par-dessus
     * posait deux fois la meme question.
     */
    @Test
    void lesSynthesesAmeliorerEtControlerNeSontPasExigees() {
        Map<String, String> answers = new HashMap<>();
        for (SheetQuestion q : service.settings().questions()) {
            if (q.section() == SheetSection.IMPROVE || q.section() == SheetSection.CONTROL) {
                answers.put(q.code(), "YES");
            }
        }
        ResolutionContent c = contenu(answers);
        service.save(PROJET, new ResolutionContent(
                c.clientName(), c.claimNumber(), c.problemOwner(), c.team(), c.openedOn(),
                c.closedOn(), c.severity(), c.failureTypeCode(), c.customerSymptoms(), c.answers(),
                c.measureSummary(), c.containmentMeasures(), c.rootCause(),
                null, null, c.whys(), c.actions(), c.ishikawaId()));

        assertThat(service.missing(PROJET, List.of(SheetSection.IMPROVE))).isEmpty();
        assertThat(service.missing(PROJET, List.of(SheetSection.CONTROL))).isEmpty();
    }

    /**
     * LE RAPPORT SE REND AVEC CES DEUX CADRES VIDES.
     *
     * <p>Les rendre facultatifs a rendu cet etat ATTEIGNABLE sur un projet
     * clos. Un rapport qui tomberait la-dessus se decouvrirait au moment de le
     * remettre au client -- le pire moment.
     */
    @Test
    void leRapportSeRendAvecLesDeuxSynthesesVides() {
        ResolutionContent c = contenu(new HashMap<>());
        service.save(PROJET, new ResolutionContent(
                c.clientName(), c.claimNumber(), c.problemOwner(), c.team(), c.openedOn(),
                c.closedOn(), c.severity(), c.failureTypeCode(), c.customerSymptoms(), c.answers(),
                c.measureSummary(), c.containmentMeasures(), c.rootCause(),
                null, null, c.whys(), c.actions(), c.ishikawaId()));

        byte[] pdf = service.claimReport(PROJET);

        assertThat(pdf).startsWith('%', 'P', 'D', 'F');
        assertThat(prose(rendu[0], "Solutions retenues")).isNull();
        assertThat(prose(rendu[0], "Plan de surveillance")).isNull();
    }

    /**
     * EN REVANCHE, « Cause racine » ET « Action de confinement » FERMENT TOUJOURS.
     *
     * <p>Sans ce banc, ouvrir deux verrous en aurait ouvert quatre sans que rien
     * ne le dise : une cause racine vide laisse un projet se clore sur un
     * diagnostic qui n'a jamais ete pose.
     */
    @Test
    void laCauseRacineEtLeConfinementFermentToujours() {
        Map<String, String> answers = new HashMap<>();
        for (SheetQuestion q : service.settings().questions()) {
            if (q.section() == SheetSection.ANALYZE || q.section() == SheetSection.CONTAIN) {
                answers.put(q.code(), "YES");
            }
        }
        ResolutionContent c = contenu(answers);
        service.save(PROJET, new ResolutionContent(
                c.clientName(), c.claimNumber(), c.problemOwner(), c.team(), c.openedOn(),
                c.closedOn(), c.severity(), c.failureTypeCode(), c.customerSymptoms(), c.answers(),
                c.measureSummary(), null, null, c.retainedSolutions(), c.surveillancePlan(),
                c.whys(), List.of(), c.ishikawaId()));

        assertThat(service.missing(PROJET, List.of(SheetSection.ANALYZE)))
                .contains("Cause racine");
        assertThat(service.missing(PROJET, List.of(SheetSection.CONTAIN)))
                .contains("Action de confinement");
    }

    // ---------- clôture du projet ----------

    @Test
    void cloreExigeToutLeQuestionnaireEtDesActionsAchevees() {
        // Une fiche vierge : tout manque, et l'absence d'action se dit à part.
        service.save(PROJET, vide());

        List<String> empeche = service.completionBlockers(PROJET);

        assertThat(empeche).contains("Aucune action : un problème ne se clôt pas sans action");
        assertThat(empeche).hasSizeGreaterThan(20);
    }

    @Test
    void uneActionInacheveeEmpecheDeClore() {
        Map<String, String> toutes = toutesLesReponses();
        ResolutionContent c = avecActions(toutes,
                new ActionLine(null, "Changer l'outil", null, ActionStatus.OPEN, null, null, 60, null));
        service.save(PROJET, c);

        assertThat(service.completionBlockers(PROJET))
                .containsExactly("Action à 60 % : « Changer l'outil »");
    }

    @Test
    void uneActionDeConfinementCompteAussiDansLaCloture() {
        // Endiguer n'exempte pas : une mesure conservatoire laissée en route est
        // une protection qu'on croit en place et qui ne l'est pas.
        Map<String, String> toutes = toutesLesReponses();
        ResolutionContent c = avecActions(toutes,
                new ActionLine(null, "Changer", null, ActionStatus.CLOSED, null, null, 100, null),
                new ActionLine(null, "Trier le stock", null, ActionStatus.OPEN, null, null, 40, null, null, true));
        service.save(PROJET, c);

        assertThat(service.completionBlockers(PROJET))
                .containsExactly("Action à 40 % : « Trier le stock »");
    }

    @Test
    void uneFicheCompleteEtDesActionsA100PermettentDeClore() {
        Map<String, String> toutes = toutesLesReponses();
        ResolutionContent c = avecActions(toutes,
                new ActionLine(null, "Changer l'outil", null, ActionStatus.CLOSED, null, null, 100, null));
        service.save(PROJET, c);

        assertThat(service.completionBlockers(PROJET)).isEmpty();
    }

    @Test
    void uneActionSansIntituleSeDesigneQuandMeme() {
        // Le domaine refuse d'ENREGISTRER une action sans intitulé ; une fiche
        // ancienne peut en porter une. Le message doit rester lisible.
        ResolutionContent c = avecActions(toutesLesReponses(),
                new ActionLine(null, null, null, ActionStatus.OPEN, null, null, 0, null));

        assertThat(ResolutionService.completionBlockers(
                com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionSettings.platformDefaults(), c))
                .containsExactly("Action à 0 % : « sans intitulé »");
    }

    @Test
    void unTresLongIntituleEstAbregeDansLeMessage() {
        Map<String, String> toutes = toutesLesReponses();
        ResolutionContent c = avecActions(toutes,
                new ActionLine(null, "A".repeat(200), null, ActionStatus.OPEN, null, null, 10, null));
        service.save(PROJET, c);

        assertThat(service.completionBlockers(PROJET)).singleElement()
                .asString().hasSizeLessThan(120).endsWith("… »");
    }

    // ---------- clôture automatique ----------

    @Test
    void uneFicheQuiNeRetientPlusRienClotLeProjetSansRevenirSurLaCharte() {
        // La condition est celle du passage manuel : questionnaire complet et
        // actions a 100 %. Remplie, elle clot le projet a l’enregistrement.
        ResolutionContent c = avecActions(toutesLesReponses(),
                new ActionLine(null, "Changer l’outil", null, ActionStatus.CLOSED, null, null, 100, null));

        service.save(PROJET, c);

        assertThat(projets.clotures).isEqualTo(1);
        assertThat(projets.cloturerLe).isEqualTo(NOW);
    }

    @Test
    void uneFicheIncompleteNeClotRien() {
        service.save(PROJET, vide());

        assertThat(projets.clotures).isZero();
    }

    @Test
    void uneActionInacheveeNeClotRien() {
        ResolutionContent c = avecActions(toutesLesReponses(),
                new ActionLine(null, "Changer l’outil", null, ActionStatus.OPEN, null, null, 60, null));

        service.save(PROJET, c);

        assertThat(projets.clotures).isZero();
    }

    @Test
    void unProjetDejaClosNEstPasRefermeAChaqueEnregistrement() {
        ResolutionContent c = avecActions(toutesLesReponses(),
                new ActionLine(null, "Changer l’outil", null, ActionStatus.CLOSED, null, null, 100, null));

        service.save(PROJET, c);
        service.save(PROJET, c);

        assertThat(projets.clotures).isEqualTo(1);
    }

    /** Toutes les réponses du questionnaire de la plateforme, pour ne tester que les actions. */
    private Map<String, String> toutesLesReponses() {
        Map<String, String> answers = new java.util.HashMap<>();
        for (com.openlab.qualitos.quality.dmaic.resolution.domain.SheetQuestion q
                : com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionDefaults.QUESTIONS) {
            answers.put(q.code(), q.answerType()
                    == com.openlab.qualitos.quality.dmaic.resolution.domain.AnswerType.TEXT ? "Réponse" : "YES");
        }
        return answers;
    }

    private static ResolutionContent avecActions(Map<String, String> answers, ActionLine... actions) {
        return new ResolutionContent("Acme", "CL-7", new Person(ACTEUR, "Alice"), List.of(),
                LocalDate.of(2026, 10, 1), null, 1, "V10", "Fissure", answers, "Mesures", "Tri", "Outil",
                "Nouvel outil", "Contrôle", List.of(), List.of(actions), null);
    }

    private static ResolutionContent vide() {
        return new ResolutionContent(null, null, null, List.of(), null, null, null, null, null, Map.of(),
                null, null, null, null, null, List.of(), List.of(), null);
    }

    @Test
    void leConfinementSeTientParSaSyntheseOuParUneActionDeConfinement() {
        ResolutionContent c = contenu(Map.of());
        ActionLine amelioration = new ActionLine(null, "Changer", null, ActionStatus.OPEN, null, null, 0, null);
        ActionLine confinement = new ActionLine(null, "Trier le stock", new Person(ACTEUR, "Alice"),
                ActionStatus.OPEN, null, null, 0, null, null, true);
        ResolutionContent sansSynthese = new ResolutionContent(c.clientName(), c.claimNumber(), c.problemOwner(),
                c.team(), c.openedOn(), c.closedOn(), c.severity(), c.failureTypeCode(), c.customerSymptoms(),
                c.answers(), c.measureSummary(), null, c.rootCause(), c.retainedSolutions(), c.surveillancePlan(),
                c.whys(), List.of(amelioration), null);
        service.save(PROJET, sansSynthese);
        assertThat(service.missing(PROJET, List.of(SheetSection.CONTAIN))).contains("Action de confinement");

        ResolutionContent avecAction = new ResolutionContent(c.clientName(), c.claimNumber(), c.problemOwner(),
                c.team(), c.openedOn(), c.closedOn(), c.severity(), c.failureTypeCode(), c.customerSymptoms(),
                c.answers(), c.measureSummary(), null, c.rootCause(), c.retainedSolutions(), c.surveillancePlan(),
                c.whys(), List.of(amelioration, confinement), null);
        assertThat(service.save(PROJET, avecAction).content().actions())
                .extracting(ActionLine::containment).containsExactly(false, true);
        assertThat(service.missing(PROJET, List.of(SheetSection.CONTAIN))).doesNotContain("Action de confinement");

        // Le rapport range chaque action à sa place : le confinement d'un côté, le plan de l'autre.
        assertThat(ResolutionService.containmentActions(avecAction)).extracting(ClaimReport.Action::action)
                .containsExactly("Trier le stock");
        assertThat(ResolutionService.actions(avecAction)).extracting(ClaimReport.Action::action)
                .containsExactly("Changer");
    }

    @Test
    void lesCasesDesPhasesEtLeLienCapaSontGardes() {
        ResolutionContent c = contenu(Map.of());
        UUID capa = UUID.randomUUID();
        ResolutionContent coche = new ResolutionContent(c.clientName(), c.claimNumber(), c.problemOwner(), c.team(),
                c.openedOn(), c.closedOn(), c.severity(), c.failureTypeCode(), c.customerSymptoms(), c.answers(),
                c.measureSummary(), c.containmentMeasures(), c.rootCause(), c.retainedSolutions(),
                c.surveillancePlan(), c.whys(),
                List.of(new ActionLine(null, "Changer", null, ActionStatus.OPEN, null, null, 0, null, capa)),
                null, true, true, false);

        ResolutionContent vu = service.save(PROJET, coche).content();

        assertThat(vu.measuresEnabled()).isTrue();
        assertThat(vu.capabilityStudy()).isTrue();
        assertThat(vu.gageRrStudy()).isFalse();
        assertThat(vu.actions().get(0).capaId()).isEqualTo(capa);
    }

    @Test
    void unePieceJointeDePhaseAdmetLePdfEtPrendLeNomDuFichier() {
        byte[] pdfBytes = {0x25, 0x50, 0x44, 0x46, 0x2D, 0x31};

        ResolutionDto.PhotoView v = service.uploadPhoto(PROJET, 21, "application/pdf", pdfBytes, null,
                "C:\\docs\\plan de mesure.pdf");

        assertThat(v.slot()).isEqualTo(21);
        assertThat(v.remark()).isEqualTo("plan_de_mesure.pdf");
        // Un emplacement de photo refuse toujours le PDF, et 16 n'existe pas.
        assertThatThrownBy(() -> service.uploadPhoto(PROJET, 2, "application/pdf", pdfBytes, null))
                .isInstanceOf(ResolutionValidationException.class);
        assertThatThrownBy(() -> service.uploadPhoto(PROJET, 16, "application/pdf", pdfBytes, null))
                .isInstanceOf(ResolutionValidationException.class);
    }
}
