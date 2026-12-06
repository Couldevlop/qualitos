package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.NcRecurrenceDeclaration;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.RecurrenceLookup;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.SimilarNc;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.SimilarNcRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Le cas d'usage se teste sans Spring, sur des ports simulés (§18.3 #7). */
class NcRecurrenceServiceTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID PRODUIT = UUID.randomUUID();
    private static final UUID ECART = UUID.randomUUID();
    private static final UUID ANCIEN = UUID.randomUUID();
    private static final UUID AUTRE_ANCIEN = UUID.randomUUID();
    private static final Instant MAINTENANT = Instant.parse("2026-12-06T10:15:30Z");
    private static final LocalDate FABRIQUE_LE = LocalDate.of(2026, 3, 17);
    private static final UUID MOI = UUID.randomUUID();

    private SimilarNcStub similaires;
    private LiensStub liens;
    private ResumeStub resumes;
    private ReaderScope portee;
    private NcRecurrenceService service;

    @BeforeEach
    void setUp() {
        similaires = new SimilarNcStub();
        liens = new LiensStub();
        resumes = new ResumeStub();
        portee = ReaderScope.all();
        service = new NcRecurrenceService(similaires, liens, resumes,
                () -> TENANT,
                new RecurrenceActorProvider() {
                    @Override public UUID currentUserId() { return null; }
                    @Override public String currentUserName() { return "Ahmed El Mouatassim"; }
                },
                () -> portee,
                Clock.fixed(MAINTENANT, ZoneOffset.UTC));
    }

    // --- Proposer ---------------------------------------------------------

    @Test
    @DisplayName("un classement incomplet ne cherche rien, et n'appelle pas la base")
    void classementIncompletNeChercheRien() {
        assertThat(service.findSimilar("PRODUCT", null, PRODUIT, null)).isEmpty();
        assertThat(service.findSimilar(null, "DIM", PRODUIT, null)).isEmpty();
        assertThat(service.findSimilar("PRODUCT", "DIM", null, null)).isEmpty();

        assertThat(similaires.appels)
                .as("interroger la base sur un classement incomplet est un coût pour rien")
                .isZero();
    }

    @Test
    @DisplayName("le classement complet rend les écarts antérieurs, l'écart courant exclu")
    void classementCompletRendLesCandidats() {
        similaires.reponse = List.of(
                new SimilarNc(ANCIEN, "Ext-NC-2026-0003", "Cote hors tolérance", "MAJOR", MAINTENANT));

        List<NcRecurrenceDto.SimilarRow> lignes =
                service.findSimilar("PRODUCT", "DIM", PRODUIT, ECART);

        assertThat(lignes).hasSize(1);
        assertThat(lignes.get(0).reference()).isEqualTo("Ext-NC-2026-0003");
        assertThat(lignes.get(0).title())
                .as("le titre est ce qui permet de reconnaître sans ouvrir la fiche")
                .isEqualTo("Cote hors tolérance");
        assertThat(similaires.dernierTenant).isEqualTo(TENANT);
        assertThat(similaires.dernierExclu).isEqualTo(ECART);
        assertThat(similaires.derniereLimite).isEqualTo(NcRecurrenceService.MAX_PROPOSED);
        assertThat(similaires.dernierLookup.natureCode()).isEqualTo("DIM");
    }

    // --- Relire -----------------------------------------------------------

    @Test
    @DisplayName("le résumé d'un écart inconnu est un 404, pas une fiche vide")
    void resumeIntrouvable() {
        assertThatThrownBy(() -> service.summary(ANCIEN))
                .isInstanceOf(NcRecurrenceNotFoundException.class);
    }

    @Test
    @DisplayName("le résumé rend ce qui permet de trancher : cause racine et actions")
    void resumeRendLeNecessaire() {
        resumes.reponse = new NcRecurrenceDto.Summary(ANCIEN, "Ext-NC-2026-0003", "Cote",
                "Constat", "MAJOR", "CLOSED", MAINTENANT, "Usure de l'outil",
                List.of(new NcRecurrenceDto.CapaLine(UUID.randomUUID(), "Ext-NC-2026-0003",
                        "Changer l'outil", "CLOSED")));

        NcRecurrenceDto.Summary resume = service.summary(ANCIEN);

        assertThat(resume.rootCause()).isEqualTo("Usure de l'outil");
        assertThat(resume.capas()).hasSize(1);
        assertThat(resumes.dernierTenant).isEqualTo(TENANT);
    }

    // --- Déclarer ---------------------------------------------------------

    @Test
    @DisplayName("sans récidive reconnue, rien n'est écrit")
    void rienSansRecidive() {
        service.declare(ECART, NcRecurrenceDeclaration.NONE);

        assertThat(liens.poses).isEmpty();
    }

    @Test
    @DisplayName("l'écart qui recommence porte un identifiant")
    void ecartCourantExige() {
        assertThatThrownBy(() -> service.declare(null, NcRecurrenceDeclaration.NONE))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("un écart ne peut pas être la reprise de lui-même")
    void pasDeLienSurSoiMeme() {
        NcRecurrenceDeclaration d = new NcRecurrenceDeclaration(List.of(ECART), FABRIQUE_LE);

        assertThatThrownBy(() -> service.declare(ECART, d))
                .isInstanceOf(NcRecurrenceValidationException.class)
                .hasMessageContaining("lui-meme");
        assertThat(liens.poses).isEmpty();
    }

    @Test
    @DisplayName("un écart antérieur introuvable chez ce client est REFUSÉ, pas ignoré")
    void ancienInconnuRefuse() {
        liens.connus = List.of(ANCIEN);   // AUTRE_ANCIEN manque
        NcRecurrenceDeclaration d =
                new NcRecurrenceDeclaration(List.of(ANCIEN, AUTRE_ANCIEN), FABRIQUE_LE);

        assertThatThrownBy(() -> service.declare(ECART, d))
                .as("l'ignorer laisserait croire que la récidive a été enregistrée")
                .isInstanceOf(NcRecurrenceValidationException.class)
                .hasMessageContaining("introuvable");
        assertThat(liens.poses).isEmpty();
    }

    @Test
    @DisplayName("les écarts reconnus sont liés, avec qui l'a déclaré et quand")
    void liensPosesAvecLActeur() {
        liens.connus = List.of(ANCIEN, AUTRE_ANCIEN);
        NcRecurrenceDeclaration d =
                new NcRecurrenceDeclaration(List.of(ANCIEN, AUTRE_ANCIEN), FABRIQUE_LE);

        service.declare(ECART, d);

        assertThat(liens.poses).containsExactly(ANCIEN, AUTRE_ANCIEN);
        assertThat(liens.dernierTenant).isEqualTo(TENANT);
        assertThat(liens.dernierNc).isEqualTo(ECART);
        assertThat(liens.dernierInstant).isEqualTo(MAINTENANT);
        assertThat(liens.dernierNom)
                .as("un rapprochement qui renverse un verdict d'efficacité se justifie")
                .isEqualTo("Ahmed El Mouatassim");
    }

    @Test
    @DisplayName("on sait de quels écarts antérieurs un écart a été déclaré la reprise")
    void relectureDesLiens() {
        liens.precedents = List.of(ANCIEN);

        assertThat(service.previousOf(ECART)).containsExactly(ANCIEN);
        assertThat(liens.dernierTenant).isEqualTo(TENANT);
    }

    // --- Portee du lecteur (ADR 0081) -------------------------------------

    @Test
    @DisplayName("la portée du lecteur descend jusqu'à la requête des candidats")
    void porteeDansLaRechercheDesCandidats() {
        portee = ReaderScope.onlyReportedBy(MOI);

        service.findSimilar("PRODUCT", "DIM", PRODUIT, null);

        assertThat(similaires.derniereportee)
                .as("sans elle, chacun se verrait proposer les écarts de ses collègues")
                .isEqualTo(ReaderScope.onlyReportedBy(MOI));
    }

    @Test
    @DisplayName("la fenêtre de relecture passe la portée : un écart hors portée est un 404")
    void porteeDansLaRelecture() {
        portee = ReaderScope.onlyReportedBy(MOI);
        resumes.reponse = null;   // l'adaptateur rend vide hors portée

        assertThatThrownBy(() -> service.summary(ANCIEN))
                .isInstanceOf(NcRecurrenceNotFoundException.class);
        assertThat(resumes.derniereportee).isEqualTo(ReaderScope.onlyReportedBy(MOI));
    }

    @Test
    @DisplayName("la portée vaut aussi au moment de poser les liens")
    void porteeDansLaDeclaration() {
        portee = ReaderScope.onlyReportedBy(MOI);
        liens.connus = List.of(ANCIEN);

        service.declare(ECART, new NcRecurrenceDeclaration(List.of(ANCIEN), FABRIQUE_LE));

        assertThat(liens.derniereportee)
                .as("un identifiant deviné ne doit pas se confirmer par le refus qu'il provoque")
                .isEqualTo(ReaderScope.onlyReportedBy(MOI));
    }

    // --- Doublures --------------------------------------------------------

    private static final class SimilarNcStub implements SimilarNcRepository {
        int appels;
        UUID dernierTenant;
        UUID dernierExclu;
        int derniereLimite;
        RecurrenceLookup dernierLookup;
        ReaderScope derniereportee;
        List<SimilarNc> reponse = List.of();

        @Override
        public List<SimilarNc> findSimilar(UUID tenantId, RecurrenceLookup lookup,
                                           UUID excluded, ReaderScope scope, int limit) {
            appels++;
            dernierTenant = tenantId;
            dernierLookup = lookup;
            dernierExclu = excluded;
            derniereportee = scope;
            derniereLimite = limit;
            return reponse;
        }
    }

    private static final class LiensStub implements NcRecurrenceLinkPort {
        final List<UUID> poses = new ArrayList<>();
        List<UUID> connus = List.of();
        List<UUID> precedents = List.of();
        UUID dernierTenant;
        UUID dernierNc;
        ReaderScope derniereportee;
        Instant dernierInstant;
        String dernierNom;

        @Override
        public void link(UUID tenantId, UUID ncId, List<UUID> previousNcIds,
                         Instant declaredAt, UUID declaredById, String declaredByName) {
            dernierTenant = tenantId;
            dernierNc = ncId;
            dernierInstant = declaredAt;
            dernierNom = declaredByName;
            poses.addAll(previousNcIds);
        }

        @Override
        public List<UUID> previousOf(UUID tenantId, UUID ncId) {
            dernierTenant = tenantId;
            return precedents;
        }

        @Override
        public List<UUID> recurrencesOf(UUID tenantId, UUID previousNcId) {
            dernierTenant = tenantId;
            return List.of();
        }

        @Override
        public List<UUID> existing(UUID tenantId, List<UUID> ncIds, ReaderScope scope) {
            dernierTenant = tenantId;
            derniereportee = scope;
            return ncIds.stream().filter(connus::contains).toList();
        }
    }

    private static final class ResumeStub implements NcSummaryPort {
        UUID dernierTenant;
        ReaderScope derniereportee;
        NcRecurrenceDto.Summary reponse;

        @Override
        public Optional<NcRecurrenceDto.Summary> summary(UUID tenantId, UUID ncId,
                                                          ReaderScope scope) {
            dernierTenant = tenantId;
            derniereportee = scope;
            return Optional.ofNullable(reponse);
        }
    }
}
