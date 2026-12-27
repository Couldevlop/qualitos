package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.standards.EvidenceType;
import com.openlab.qualitos.quality.standards.StandardsDto;
import com.openlab.qualitos.quality.standards.StandardsService;
import com.openlab.qualitos.quality.standards.suggestion.application.EvidenceSuggestionService;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionDto;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts;
import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisFailure;
import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisOutcome;
import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisStatus;
import com.openlab.qualitos.quality.standards.suggestion.domain.Assessment;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLinkType;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import com.openlab.qualitos.quality.standards.suggestion.domain.DocumentExcerpt;
import com.openlab.qualitos.quality.standards.suggestion.domain.DocumentRef;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceAnalysis;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestion;
import com.openlab.qualitos.quality.standards.suggestion.domain.RefusalReason;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionOrigin;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStateException;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStatus;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionTarget;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionVerdict;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Le registre des suggestions sur un VRAI PostgreSQL, schéma posé par Flyway (V199).
 *
 * Les analyses en arrière-plan (V202) passent par le même serveur, comme le catalogue
 * livré : seuls l'IA et la lecture du document y sont simulées.
 *
 * <p>Le profil {@code test} bâtit H2 depuis les entités : la migration n'y tourne
 * pas, et ses contrôles ({@code CHECK}, unicité) ne s'y appliquent pas. Ici,
 * l'adaptateur écrit et relit par le schéma réel : une colonne oubliée, une
 * valeur d'énumération absente d'un {@code CHECK} se verraient avant la production.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class EvidenceSuggestionsOnPostgresTest {

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void surLeVraiServeur(DynamicPropertyRegistry registre) {
        registre.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registre.add("spring.datasource.username", POSTGRES::getUsername);
        registre.add("spring.datasource.password", POSTGRES::getPassword);
        registre.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registre.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registre.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registre.add("spring.flyway.enabled", () -> "true");
        registre.add("spring.flyway.locations", () -> "classpath:db/migration");
        registre.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        registre.add("spring.flyway.user", POSTGRES::getUsername);
        registre.add("spring.flyway.password", POSTGRES::getPassword);
        registre.add("spring.security.oauth2.resourceserver.jwt.issuer-uri",
                () -> "http://localhost:9999/realms/test");
    }

    @Autowired EvidenceSuggestionRepositoryAdapter repository;
    @Autowired JdbcTemplate jdbc;
    @Autowired UnproposedAnalysisRepositoryAdapter unproposed;
    @Autowired PlatformTransactionManager transactions;
    @Autowired EvidenceAnalysisRepositoryAdapter analyses;
    @Autowired StandardsService standards;
    @Autowired EvidenceSuggestionService suggestions;
    @MockitoBean SuggestionPorts.EvidenceAssessor assessor;
    @MockitoBean SuggestionPorts.DocumentContentReader documents;

    static final Instant NOW = Instant.parse("2026-12-18T09:00:00Z");

    static SuggestionOrigin origin(UUID evidence) {
        return new SuggestionOrigin(evidence, UUID.randomUUID(), new ClauseKey("iso-9001", "5.2"),
                new DocumentRef(UUID.randomUUID(), "Politique qualité v3.2", UUID.randomUUID(), 3,
                        "PUBLISHED", true, "a".repeat(64)));
    }

    static EvidenceSuggestion pending(UUID tenant, UUID evidence, String clause, Instant at) {
        return EvidenceSuggestion.propose(UUID.randomUUID(), tenant, origin(evidence),
                new SuggestionTarget(UUID.randomUUID(), new ClauseKey("iso-14001", clause), CatalogueLinkType.EQUIVALENT, 95),
                new Assessment(SuggestionVerdict.PARTIAL, 92, "Il manque l'environnement",
                        "Nous nous engageons à améliorer", 1, List.of("Prévention des pollutions", "Protection"), true),
                at);
    }

    @Test
    void une_suggestion_s_ecrit_se_relit_et_garde_sa_decision() {
        UUID tenant = UUID.randomUUID();
        UUID evidence = UUID.randomUUID();
        EvidenceSuggestion s = repository.save(pending(tenant, evidence, "5.2", NOW));

        EvidenceSuggestion read = repository.findById(tenant, s.getId()).orElseThrow();
        assertThat(read.getAssessment().missing()).containsExactly("Prévention des pollutions", "Protection");
        assertThat(read.getAssessment().textTruncated()).isTrue();
        assertThat(read.getOrigin().document().signed()).isTrue();
        assertThat(read.getTarget().linkConfidence()).isEqualTo(95);
        assertThat(read.getStatus()).isEqualTo(SuggestionStatus.PENDING);
        assertThat(repository.existsFor(tenant, evidence, new ClauseKey("iso-14001", "5.2"))).isTrue();
        assertThat(repository.existsFor(tenant, evidence, new ClauseKey("iso-14001", "7.5"))).isFalse();

        read.refuse(UUID.randomUUID(), NOW.plusSeconds(60), RefusalReason.INSUFFICIENT_CONTENT);
        repository.save(read);
        EvidenceSuggestion refused = repository.findById(tenant, s.getId()).orElseThrow();
        assertThat(refused.getStatus()).isEqualTo(SuggestionStatus.REFUSED);
        assertThat(refused.getRefusalReason()).isEqualTo(RefusalReason.INSUFFICIENT_CONTENT);
        assertThat(refused.getDecidedAt()).isEqualTo(NOW.plusSeconds(60));
    }

    @Test
    void chaque_decision_et_le_lien_trop_faible_passent_les_controles_du_schema() {
        UUID tenant = UUID.randomUUID();
        EvidenceSuggestion accepted = pending(tenant, UUID.randomUUID(), "5.2", NOW);
        accepted.acceptAsPartial(UUID.randomUUID(), NOW);
        repository.save(accepted);
        EvidenceSuggestion weak = EvidenceSuggestion.tooWeak(UUID.randomUUID(), tenant, origin(UUID.randomUUID()),
                new SuggestionTarget(UUID.randomUUID(), new ClauseKey("iso-45001", "6.1"), CatalogueLinkType.RELATED, 60),
                NOW);
        repository.save(weak);

        EvidenceSuggestion readWeak = repository.findById(tenant, weak.getId()).orElseThrow();
        assertThat(readWeak.getAssessment()).isNull();
        assertThat(readWeak.getStatus()).isEqualTo(SuggestionStatus.NOT_PROPOSED);
        assertThat(repository.findById(tenant, accepted.getId()).orElseThrow().getStatus())
                .isEqualTo(SuggestionStatus.ACCEPTED_PARTIAL);
    }

    @Test
    void la_liste_est_propre_au_client_et_la_plus_recente_d_abord() {
        UUID tenant = UUID.randomUUID();
        EvidenceSuggestion older = repository.save(pending(tenant, UUID.randomUUID(), "5.2", NOW));
        EvidenceSuggestion newer = repository.save(pending(tenant, UUID.randomUUID(), "5.2", NOW.plusSeconds(5)));
        repository.save(pending(UUID.randomUUID(), UUID.randomUUID(), "5.2", NOW));

        assertThat(repository.findByTenant(tenant)).extracting(EvidenceSuggestion::getId)
                .containsExactly(newer.getId(), older.getId());
        assertThat(repository.findById(UUID.randomUUID(), older.getId())).isEmpty();
    }

    @Test
    void une_preuve_ne_se_propose_qu_une_fois_par_clause_visee() {
        UUID tenant = UUID.randomUUID();
        UUID evidence = UUID.randomUUID();
        repository.save(pending(tenant, evidence, "5.2", NOW));
        assertThatThrownBy(() -> repository.save(pending(tenant, evidence, "5.2", NOW)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void accepter_et_refuser_en_meme_temps_ne_peuvent_aboutir_tous_deux() {
        UUID tenant = UUID.randomUUID();
        EvidenceSuggestion s = repository.save(pending(tenant, UUID.randomUUID(), "5.2", NOW));
        TransactionTemplate decision = new TransactionTemplate(transactions);
        TransactionTemplate concurrente = new TransactionTemplate(transactions);
        concurrente.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> decision.executeWithoutResult(status -> {
            EvidenceSuggestion acceptee = repository.findById(tenant, s.getId()).orElseThrow();
            // Une autre personne refuse la même suggestion, et sa décision est validée la première.
            concurrente.executeWithoutResult(other -> {
                EvidenceSuggestion refusee = repository.findById(tenant, s.getId()).orElseThrow();
                refusee.refuse(UUID.randomUUID(), NOW, RefusalReason.OUT_OF_SCOPE);
                repository.save(refusee);
            });
            acceptee.acceptAsPartial(UUID.randomUUID(), NOW);
            repository.save(acceptee);
        })).isInstanceOf(SuggestionStateException.class);

        EvidenceSuggestion lue = repository.findById(tenant, s.getId()).orElseThrow();
        assertThat(lue.getStatus()).isEqualTo(SuggestionStatus.REFUSED);
        assertThat(lue.getRefusalReason()).isEqualTo(RefusalReason.OUT_OF_SCOPE);
    }

    @Test
    void une_analyse_sans_proposition_tient_a_la_version_du_document_et_reste_hors_des_suggestions() {
        UUID tenant = UUID.randomUUID();
        UUID evidence = UUID.randomUUID();
        UUID v3 = UUID.randomUUID();
        ClauseKey target = new ClauseKey("iso-14001", "5.2");

        unproposed.record(tenant, evidence, target, v3, NOW);
        unproposed.record(tenant, evidence, target, v3, NOW.plusSeconds(5));

        assertThat(unproposed.exists(tenant, evidence, target, v3)).isTrue();
        assertThat(unproposed.exists(tenant, evidence, target, UUID.randomUUID())).isFalse();
        assertThat(unproposed.exists(UUID.randomUUID(), evidence, target, v3)).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM standard_evidence_unproposed_analyses "
                + "WHERE tenant_id = ?", Integer.class, tenant)).isEqualTo(1);
        assertThat(repository.findByTenant(tenant)).isEmpty();
        assertThat(repository.existsFor(tenant, evidence, target)).isFalse();
    }

    @Test
    void un_refus_sans_motif_est_refuse_par_la_base() {
        UUID tenant = UUID.randomUUID();
        EvidenceSuggestion s = repository.save(pending(tenant, UUID.randomUUID(), "5.2", NOW));
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE standard_evidence_suggestions SET status = 'REFUSED' WHERE id = ?", s.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void une_ecriture_d_un_autre_client_est_refusee() {
        UUID tenant = UUID.randomUUID();
        EvidenceSuggestion s = repository.save(pending(tenant, UUID.randomUUID(), "5.2", NOW));
        EvidenceSuggestion forged = EvidenceSuggestion.rehydrate(s.getId(), UUID.randomUUID(), s.getOrigin(),
                s.getTarget(), s.getAssessment(), s.getStatus(), s.getCreatedAt(), null, null, null);
        assertThatThrownBy(() -> repository.save(forged)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void la_table_porte_tenant_id_pour_l_isolation_par_la_base() {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM information_schema.columns "
                + "WHERE table_name = 'standard_evidence_suggestions' AND column_name = 'tenant_id'", Integer.class);
        assertThat(count).isEqualTo(1);
    }

    // ------------------------------------------------------------------ analyses en arrière-plan (V202)

    static EvidenceAnalysis analysis(UUID tenant, UUID adoption, UUID evidence, Instant at) {
        return EvidenceAnalysis.start(UUID.randomUUID(), tenant, adoption, evidence, UUID.randomUUID(), at);
    }

    @Test
    void une_analyse_s_ecrit_en_cours_puis_se_relit_aboutie() {
        UUID tenant = UUID.randomUUID();
        UUID evidence = UUID.randomUUID();
        EvidenceAnalysis a = analyses.save(analysis(tenant, UUID.randomUUID(), evidence, NOW));
        assertThat(analyses.findRunning(tenant, evidence)).map(EvidenceAnalysis::getId).contains(a.getId());

        a.complete(AnalysisOutcome.PROPOSED, 2, 1, NOW.plusSeconds(182));
        analyses.save(a);

        EvidenceAnalysis read = analyses.findById(tenant, a.getId()).orElseThrow();
        assertThat(read.getStatus()).isEqualTo(AnalysisStatus.DONE);
        assertThat(read.getOutcome()).isEqualTo(AnalysisOutcome.PROPOSED);
        assertThat(read.getProposed()).isEqualTo(2);
        assertThat(read.getTooWeak()).isEqualTo(1);
        assertThat(read.getFinishedAt()).isEqualTo(NOW.plusSeconds(182));
        assertThat(analyses.findRunning(tenant, evidence)).isEmpty();
        assertThat(analyses.findById(UUID.randomUUID(), a.getId())).isEmpty();
    }

    @Test
    void chaque_echec_passe_les_controles_du_schema() {
        UUID tenant = UUID.randomUUID();
        for (AnalysisFailure why : AnalysisFailure.values()) {
            EvidenceAnalysis a = analyses.save(analysis(tenant, UUID.randomUUID(), UUID.randomUUID(), NOW));
            a.fail(why, NOW.plusSeconds(1));
            analyses.save(a);
            assertThat(analyses.findById(tenant, a.getId()).orElseThrow().getFailure()).isEqualTo(why);
        }
        for (AnalysisOutcome outcome : AnalysisOutcome.values()) {
            EvidenceAnalysis a = analyses.save(analysis(tenant, UUID.randomUUID(), UUID.randomUUID(), NOW));
            a.complete(outcome, 0, 0, NOW.plusSeconds(1));
            analyses.save(a);
            assertThat(analyses.findById(tenant, a.getId()).orElseThrow().getOutcome()).isEqualTo(outcome);
        }
    }

    @Test
    void une_seule_analyse_en_cours_par_preuve_meme_sous_deux_demandes() {
        UUID tenant = UUID.randomUUID();
        UUID evidence = UUID.randomUUID();
        EvidenceAnalysis first = analyses.save(analysis(tenant, UUID.randomUUID(), evidence, NOW));
        assertThatThrownBy(() -> analyses.save(analysis(tenant, UUID.randomUUID(), evidence, NOW)))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Close, elle laisse partir la suivante.
        first.fail(AnalysisFailure.EXPIRED, NOW.plusSeconds(901));
        analyses.save(first);
        assertThat(analyses.save(analysis(tenant, UUID.randomUUID(), evidence, NOW.plusSeconds(902))).isRunning())
                .isTrue();
    }

    @Test
    void les_analyses_en_cours_d_une_adoption_se_relisent_la_plus_recente_d_abord() {
        UUID tenant = UUID.randomUUID();
        UUID adoption = UUID.randomUUID();
        EvidenceAnalysis older = analyses.save(analysis(tenant, adoption, UUID.randomUUID(), NOW));
        EvidenceAnalysis newer = analyses.save(analysis(tenant, adoption, UUID.randomUUID(), NOW.plusSeconds(5)));
        EvidenceAnalysis done = analyses.save(analysis(tenant, adoption, UUID.randomUUID(), NOW));
        done.complete(AnalysisOutcome.NO_CANDIDATE, 0, 0, NOW);
        analyses.save(done);
        analyses.save(analysis(UUID.randomUUID(), adoption, UUID.randomUUID(), NOW));

        assertThat(analyses.findRunningByAdoption(tenant, adoption)).extracting(EvidenceAnalysis::getId)
                .containsExactly(newer.getId(), older.getId());
    }

    @Test
    void un_etat_incoherent_est_refuse_par_la_base() {
        UUID tenant = UUID.randomUUID();
        EvidenceAnalysis a = analyses.save(analysis(tenant, UUID.randomUUID(), UUID.randomUUID(), NOW));
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE standard_evidence_analyses SET status = 'DONE', finished_at = now() WHERE id = ?", a.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE standard_evidence_analyses SET status = 'FAILED', failure = 'ERROR' WHERE id = ?", a.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void une_analyse_d_un_autre_client_ne_s_ecrase_pas() {
        UUID tenant = UUID.randomUUID();
        EvidenceAnalysis a = analyses.save(analysis(tenant, UUID.randomUUID(), UUID.randomUUID(), NOW));
        EvidenceAnalysis forged = EvidenceAnalysis.rehydrate(a.getId(), UUID.randomUUID(), a.getAdoptionId(),
                a.getEvidenceId(), a.getRequestedBy(), a.getStartedAt(), AnalysisStatus.RUNNING, null, 0, 0, null,
                null);
        assertThatThrownBy(() -> analyses.save(forged)).isInstanceOf(IllegalStateException.class);
    }

    // ------------------------------------------------------------------ le vrai catalogue, d'une norme à l'autre

    static final String PASSAGE = "Chaque lot porte un numéro unique, du magasin à l'expédition";

    @Test
    void une_preuve_iso_9001_8_5_2_couvre_l_as9100_8_5_2_une_fois_acceptee() {
        suggestionPuisAcceptation("iso-9001", "as9100");
    }

    @Test
    void une_preuve_as9100_8_5_2_ne_couvre_que_l_exigence_8_5_2_de_l_iso_9001() {
        suggestionPuisAcceptation("as9100", "iso-9001");
    }

    @Test
    void une_preuve_iso_9001_8_5_1_ne_propose_rien_pour_l_as9100_8_5_2() {
        enTantQueClient(() -> {
            StandardsDto.AdoptionResponse source = adopte("iso-9001");
            adopte("as9100");
            UUID preuve = deposePreuve(source, "8.5.1");

            assertThat(suggestions.analyze(source.id(), preuve).outcome()).isEqualTo(AnalysisOutcome.NO_CANDIDATE);
            assertThat(suggestions.overview("as9100").pending()).isEmpty();
        });
    }

    /** Les deux normes adoptées, un document posé sur la 8.5.2 de l'une : la 8.5.2 de l'autre, et elle seule. */
    private void suggestionPuisAcceptation(String origine, String visee) {
        enTantQueClient(() -> {
            StandardsDto.AdoptionResponse source = adopte(origine);
            StandardsDto.AdoptionResponse cible = adopte(visee);
            UUID preuve = deposePreuve(source, "8.5.2");
            int exigences = standards.computeAlignment(cible.id()).totalRequirements();

            assertThat(suggestions.analyze(source.id(), preuve).outcome()).isEqualTo(AnalysisOutcome.PROPOSED);

            StandardsDto.RequirementDetail exigence = exigence(visee, "8.5.2");
            ArgumentCaptor<SuggestionPorts.EvidenceAssessor.Request> demande =
                    ArgumentCaptor.forClass(SuggestionPorts.EvidenceAssessor.Request.class);
            verify(assessor).assess(demande.capture());
            assertThat(demande.getValue().candidates()).singleElement()
                    .satisfies(c -> assertThat(c.text().requirements()).containsExactly(exigence.text()));

            SuggestionDto.Overview ecran = suggestions.overview(visee);
            assertThat(ecran.pending()).singleElement().satisfies(s -> {
                assertThat(s.sourceClauseCode()).isEqualTo("8.5.2");
                assertThat(s.targetClauseCode()).isEqualTo("8.5.2");
                assertThat(s.linkType()).isEqualTo(CatalogueLinkType.EQUIVALENT);
                assertThat(s.linkConfidence()).isEqualTo(100);
            });
            int uneExigence = (int) Math.round(100d / exigences);
            assertThat(ecran.compliance()).isEqualTo(new SuggestionDto.Compliance(0, uneExigence));

            suggestions.accept(ecran.pending().getFirst().id());

            assertThat(standards.listEvidence(cible.id())).extracting(StandardsDto.EvidenceResponse::requirementId)
                    .containsExactly(exigence.id());
            assertThat(standards.computeAlignment(cible.id()).coveredRequirements()).isEqualTo(1);
            assertThat(suggestions.overview(visee).compliance())
                    .isEqualTo(new SuggestionDto.Compliance(uneExigence, 0));
        });
    }

    private void enTantQueClient(Runnable scenario) {
        when(documents.read(any())).thenAnswer(call -> Optional.of(
                new SuggestionPorts.DocumentContentReader.DocumentContent(new DocumentRef(call.getArgument(0),
                        "Procédure de traçabilité", UUID.randomUUID(), 1, "PUBLISHED", true, "a".repeat(64)),
                        List.of(PASSAGE + "."), true)));
        when(assessor.assess(any())).thenAnswer(call -> {
            SuggestionPorts.EvidenceAssessor.Request demande = call.getArgument(0);
            return new SuggestionPorts.EvidenceAssessor.Outcome(new DocumentExcerpt(demande.pages(), false),
                    demande.candidates().stream().map(c -> new SuggestionPorts.EvidenceAssessor.RawAssessment(
                            c.key(), SuggestionVerdict.FITS, 90, "La traçabilité est décrite", PASSAGE,
                            List.of())).toList(), true);
        });
        Jwt jeton = Jwt.withTokenValue("jeton").header("alg", "none").subject(UUID.randomUUID().toString()).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jeton, List.of()));
        TenantContext.setTenantId(UUID.randomUUID().toString());
        try {
            new TransactionTemplate(transactions).executeWithoutResult(status -> scenario.run());
        } finally {
            TenantContext.clear();
            SecurityContextHolder.clearContext();
        }
    }

    private StandardsDto.AdoptionResponse adopte(String norme) {
        return standards.adopt(new StandardsDto.AdoptRequest(standards.getStandardByCode(norme).id(),
                null, null, null, null));
    }

    private UUID deposePreuve(StandardsDto.AdoptionResponse adoption, String code) {
        return standards.linkEvidence(adoption.id(), new StandardsDto.LinkEvidenceRequest(
                exigence(adoption.standardCode(), code).id(), EvidenceType.DOCUMENT, UUID.randomUUID(), null, null,
                UUID.randomUUID())).id();
    }

    private StandardsDto.RequirementDetail exigence(String norme, String code) {
        return standards.getStandardByCode(norme).sections().stream().flatMap(s -> s.clauses().stream())
                .flatMap(c -> c.requirements().stream()).filter(r -> r.code().equals(code)).findFirst().orElseThrow();
    }
}
