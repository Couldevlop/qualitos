package com.openlab.qualitos.quality.standards.suggestion.application;

import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.AnalysisExecutor.Admission;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.SourceEvidenceLookup.SourceEvidence;
import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisFailure;
import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisOutcome;
import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisStatus;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceAnalysis;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceAnalysisRepository;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** L'analyse en arrière-plan, ports simulés, sans contexte Spring. */
class EvidenceAnalysisServiceTest {

    static final UUID TENANT = UUID.randomUUID();
    static final UUID ACTOR = UUID.randomUUID();
    static final UUID ADOPTION = UUID.randomUUID();
    static final UUID EVIDENCE = UUID.randomUUID();
    static final Instant T0 = Instant.parse("2026-12-20T09:00:00Z");

    /** Une horloge qu'on avance à la main. */
    static final class MovingClock extends Clock {
        Instant now = T0;

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    MovingClock clock;
    InMemoryAnalyses analyses;
    EvidenceSuggestionService suggestions;
    Map<UUID, SourceEvidence> sources;
    Admission admission;
    List<Runnable> submitted;
    List<UUID> submittedTenants;
    EvidenceAnalysisService service;

    @BeforeEach
    void setUp() {
        clock = new MovingClock();
        analyses = new InMemoryAnalyses();
        suggestions = mock(EvidenceSuggestionService.class);
        sources = new LinkedHashMap<>();
        sources.put(EVIDENCE, new SourceEvidence(EVIDENCE, ADOPTION, new ClauseKey("iso-9001", "5.2"), new ClauseKey("iso-9001", "5.2"),
                UUID.randomUUID()));
        admission = Admission.ACCEPTED;
        submitted = new ArrayList<>();
        submittedTenants = new ArrayList<>();
        service = new EvidenceAnalysisService(suggestions, analyses,
                (adoption, id) -> Optional.ofNullable(sources.get(id)).filter(e -> e.adoptionId().equals(adoption)),
                (tenant, id, work) -> {
                    if (admission == Admission.ACCEPTED) {
                        submitted.add(work);
                        submittedTenants.add(tenant);
                    }
                    return admission;
                },
                () -> TENANT, () -> ACTOR, clock);
    }

    @Test
    void lancer_rend_la_main_tout_de_suite_puis_le_fil_de_fond_clot_l_analyse() {
        when(suggestions.analyze(ADOPTION, EVIDENCE))
                .thenReturn(new SuggestionDto.AnalysisResult(AnalysisOutcome.PROPOSED, 2, 1));

        SuggestionDto.AnalysisView started = service.start(ADOPTION, EVIDENCE);

        assertThat(started.status()).isEqualTo(AnalysisStatus.RUNNING);
        assertThat(started.startedAt()).isEqualTo(T0);
        assertThat(submittedTenants).containsExactly(TENANT);
        verify(suggestions, never()).analyze(ADOPTION, EVIDENCE);
        assertThat(analyses.store.get(started.id()).getRequestedBy()).isEqualTo(ACTOR);

        clock.now = T0.plusSeconds(182);
        submitted.get(0).run();

        SuggestionDto.AnalysisView done = service.get(started.id());
        assertThat(done.status()).isEqualTo(AnalysisStatus.DONE);
        assertThat(done.outcome()).isEqualTo(AnalysisOutcome.PROPOSED);
        assertThat(done.proposed()).isEqualTo(2);
        assertThat(done.tooWeak()).isEqualTo(1);
        assertThat(done.finishedAt()).isEqualTo(T0.plusSeconds(182));
    }

    @Test
    void une_panne_clot_l_analyse_en_echec_sans_remonter() {
        when(suggestions.analyze(ADOPTION, EVIDENCE)).thenThrow(new IllegalStateException("passerelle IA"));
        SuggestionDto.AnalysisView started = service.start(ADOPTION, EVIDENCE);

        submitted.get(0).run();

        SuggestionDto.AnalysisView failed = service.get(started.id());
        assertThat(failed.status()).isEqualTo(AnalysisStatus.FAILED);
        assertThat(failed.failure()).isEqualTo(AnalysisFailure.ERROR);
        assertThat(failed.outcome()).isNull();
    }

    @Test
    void relancer_pendant_qu_elle_tourne_rend_celle_qui_tourne() {
        SuggestionDto.AnalysisView first = service.start(ADOPTION, EVIDENCE);
        SuggestionDto.AnalysisView again = service.start(ADOPTION, EVIDENCE);

        assertThat(again.id()).isEqualTo(first.id());
        assertThat(submitted).hasSize(1);
    }

    @Test
    void une_orpheline_passee_son_echeance_laisse_partir_une_nouvelle_analyse() {
        SuggestionDto.AnalysisView orphan = service.start(ADOPTION, EVIDENCE);
        clock.now = T0.plus(EvidenceAnalysis.DEADLINE).plusSeconds(1);

        SuggestionDto.AnalysisView fresh = service.start(ADOPTION, EVIDENCE);

        assertThat(fresh.id()).isNotEqualTo(orphan.id());
        assertThat(fresh.status()).isEqualTo(AnalysisStatus.RUNNING);
        assertThat(analyses.store.get(orphan.id()).getFailure()).isEqualTo(AnalysisFailure.EXPIRED);
        assertThat(submitted).hasSize(2);
    }

    @Test
    void une_orpheline_se_lit_expiree_et_son_resultat_tardif_ne_l_ecrase_pas() {
        when(suggestions.analyze(ADOPTION, EVIDENCE))
                .thenReturn(new SuggestionDto.AnalysisResult(AnalysisOutcome.PROPOSED, 1, 0));
        SuggestionDto.AnalysisView started = service.start(ADOPTION, EVIDENCE);
        clock.now = T0.plus(EvidenceAnalysis.DEADLINE).plus(Duration.ofMinutes(1));

        SuggestionDto.AnalysisView read = service.get(started.id());
        assertThat(read.status()).isEqualTo(AnalysisStatus.FAILED);
        assertThat(read.failure()).isEqualTo(AnalysisFailure.EXPIRED);

        submitted.get(0).run();
        assertThat(service.get(started.id()).failure()).isEqualTo(AnalysisFailure.EXPIRED);
        verify(suggestions, never()).analyze(ADOPTION, EVIDENCE);
    }

    @Test
    void une_analyse_expiree_pendant_que_l_ia_repondait_reste_expiree() {
        SuggestionDto.AnalysisView started = service.start(ADOPTION, EVIDENCE);
        when(suggestions.analyze(ADOPTION, EVIDENCE)).thenAnswer(inv -> {
            analyses.store.get(started.id()).fail(AnalysisFailure.EXPIRED, T0.plus(EvidenceAnalysis.DEADLINE));
            return new SuggestionDto.AnalysisResult(AnalysisOutcome.PROPOSED, 1, 0);
        });

        submitted.get(0).run();

        assertThat(analyses.store.get(started.id()).getFailure()).isEqualTo(AnalysisFailure.EXPIRED);
        assertThat(analyses.store.get(started.id()).getOutcome()).isNull();
    }

    @Test
    void une_analyse_qui_aboutit_dans_son_delai_se_lit_telle_quelle() {
        SuggestionDto.AnalysisView started = service.start(ADOPTION, EVIDENCE);
        clock.now = T0.plusSeconds(60);
        assertThat(service.get(started.id()).status()).isEqualTo(AnalysisStatus.RUNNING);
    }

    @Test
    void un_fil_de_fond_plein_rend_l_analyse_en_echec_avec_sa_raison() {
        admission = Admission.FULL;
        SuggestionDto.AnalysisView full = service.start(ADOPTION, EVIDENCE);
        assertThat(full.status()).isEqualTo(AnalysisStatus.FAILED);
        assertThat(full.failure()).isEqualTo(AnalysisFailure.SATURATED);

        admission = Admission.TENANT_BUSY;
        UUID other = UUID.randomUUID();
        sources.put(other, new SourceEvidence(other, ADOPTION, new ClauseKey("iso-9001", "7.5"), new ClauseKey("iso-9001", "7.5"), null));
        SuggestionDto.AnalysisView busy = service.start(ADOPTION, other);
        assertThat(busy.failure()).isEqualTo(AnalysisFailure.TENANT_BUSY);
        assertThat(submitted).isEmpty();
    }

    @Test
    void une_preuve_inconnue_ou_d_une_autre_adoption_ne_lance_rien() {
        assertThatThrownBy(() -> service.start(ADOPTION, UUID.randomUUID()))
                .isInstanceOf(SuggestionNotFoundException.class);
        assertThatThrownBy(() -> service.start(UUID.randomUUID(), EVIDENCE))
                .isInstanceOf(SuggestionNotFoundException.class);
        assertThat(analyses.store).isEmpty();
        assertThat(submitted).isEmpty();
    }

    @Test
    void une_analyse_inconnue_est_introuvable() {
        UUID unknown = UUID.randomUUID();
        assertThatThrownBy(() -> service.get(unknown)).isInstanceOf(SuggestionNotFoundException.class);
    }

    @Test
    void le_fil_de_fond_ignore_une_analyse_disparue_ou_deja_close() {
        service.run(TENANT, UUID.randomUUID());
        SuggestionDto.AnalysisView started = service.start(ADOPTION, EVIDENCE);
        EvidenceAnalysis a = analyses.store.get(started.id());
        a.complete(AnalysisOutcome.NO_CANDIDATE, 0, 0, T0);
        service.run(TENANT, started.id());
        verify(suggestions, never()).analyze(ADOPTION, EVIDENCE);
    }

    @Test
    void les_analyses_en_cours_d_une_adoption_se_relisent_sans_les_orphelines() {
        UUID other = UUID.randomUUID();
        sources.put(other, new SourceEvidence(other, ADOPTION, new ClauseKey("iso-9001", "7.5"), new ClauseKey("iso-9001", "7.5"), null));
        SuggestionDto.AnalysisView older = service.start(ADOPTION, EVIDENCE);
        clock.now = T0.plus(Duration.ofMinutes(10));
        SuggestionDto.AnalysisView newer = service.start(ADOPTION, other);

        assertThat(service.running(ADOPTION)).extracting(SuggestionDto.AnalysisView::id)
                .containsExactly(newer.id(), older.id());
        assertThat(service.running(UUID.randomUUID())).isEmpty();

        clock.now = T0.plus(EvidenceAnalysis.DEADLINE).plusSeconds(1);
        assertThat(service.running(ADOPTION)).extracting(SuggestionDto.AnalysisView::id)
                .containsExactly(newer.id());
        assertThat(analyses.store.get(older.id()).getFailure()).isEqualTo(AnalysisFailure.EXPIRED);
    }

    @Test
    void la_construction_exige_chaque_port() {
        assertThatThrownBy(() -> new EvidenceAnalysisService(null, null, null, null, null, null, null))
                .isInstanceOf(NullPointerException.class);
    }

    static final class InMemoryAnalyses implements EvidenceAnalysisRepository {

        final Map<UUID, EvidenceAnalysis> store = new LinkedHashMap<>();

        @Override
        public EvidenceAnalysis save(EvidenceAnalysis analysis) {
            store.put(analysis.getId(), analysis);
            return analysis;
        }

        @Override
        public Optional<EvidenceAnalysis> findById(UUID tenantId, UUID id) {
            return Optional.ofNullable(store.get(id)).filter(a -> a.getTenantId().equals(tenantId));
        }

        @Override
        public Optional<EvidenceAnalysis> findRunning(UUID tenantId, UUID evidenceId) {
            return store.values().stream()
                    .filter(a -> a.getTenantId().equals(tenantId) && a.getEvidenceId().equals(evidenceId))
                    .filter(EvidenceAnalysis::isRunning)
                    .findFirst();
        }

        @Override
        public List<EvidenceAnalysis> findRunningByAdoption(UUID tenantId, UUID adoptionId) {
            return store.values().stream()
                    .filter(a -> a.getTenantId().equals(tenantId) && a.getAdoptionId().equals(adoptionId))
                    .filter(EvidenceAnalysis::isRunning)
                    .sorted(Comparator.comparing(EvidenceAnalysis::getStartedAt))
                    .toList();
        }
    }
}
