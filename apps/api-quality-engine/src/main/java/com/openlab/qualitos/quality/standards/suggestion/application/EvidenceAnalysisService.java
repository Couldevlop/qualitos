package com.openlab.qualitos.quality.standards.suggestion.application;

import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionDto.AnalysisResult;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionDto.AnalysisView;
import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisFailure;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceAnalysis;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceAnalysisRepository;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * L'analyse d'une preuve, menée en arrière-plan au moment où on la rattache.
 *
 * <p>Mesuré en préproduction (Lucie-7B sur processeur) : 51 s pour un document de
 * quelques lignes, 182 s pour un document de 20 000 caractères, quand l'ingress coupe
 * à 60 s. Une analyse synchrone échouait donc en 504 pendant que le moteur terminait
 * l'appel dans le vide. La demande rend maintenant tout de suite l'analyse, que l'écran
 * relit jusqu'à ce qu'elle aboutisse ; le formulaire n'attend plus.
 *
 * <p>Le travail lui-même est celui de {@link EvidenceSuggestionService#analyze} : ses
 * garde-fous (candidats du catalogue, passage retrouvé, rien qui compte avant une
 * décision humaine) ne changent pas.
 *
 * <p>Une seule analyse en cours par preuve : relancer pendant qu'elle tourne rend celle
 * qui tourne. Passé son échéance, une analyse orpheline (moteur redémarré) est déclarée
 * expirée à la lecture, et une nouvelle peut partir.
 *
 * <p>Classe simple, sans annotation de cadre (CLAUDE.md §18.3).
 */
public class EvidenceAnalysisService {

    private final EvidenceSuggestionService suggestions;
    private final EvidenceAnalysisRepository analyses;
    private final SuggestionPorts.SourceEvidenceLookup sources;
    private final SuggestionPorts.AnalysisExecutor executor;
    private final SuggestionPorts.TenantProvider tenants;
    private final SuggestionPorts.ActorProvider actors;
    private final Clock clock;

    @SuppressWarnings("java:S107") // un port par dépendance : c'est ce qui rend le cas d'usage testable
    public EvidenceAnalysisService(EvidenceSuggestionService suggestions,
                                   EvidenceAnalysisRepository analyses,
                                   SuggestionPorts.SourceEvidenceLookup sources,
                                   SuggestionPorts.AnalysisExecutor executor,
                                   SuggestionPorts.TenantProvider tenants,
                                   SuggestionPorts.ActorProvider actors,
                                   Clock clock) {
        this.suggestions = Objects.requireNonNull(suggestions);
        this.analyses = Objects.requireNonNull(analyses);
        this.sources = Objects.requireNonNull(sources);
        this.executor = Objects.requireNonNull(executor);
        this.tenants = Objects.requireNonNull(tenants);
        this.actors = Objects.requireNonNull(actors);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * Lance l'analyse de cette preuve et rend la main tout de suite.
     *
     * <p>Si le fil de fond refuse le travail, l'analyse est rendue en échec avec sa
     * raison : rien n'est lancé, et l'écran le dit.
     */
    public AnalysisView start(UUID adoptionId, UUID evidenceId) {
        UUID tenantId = tenants.requireTenantId();
        UUID actor = actors.requireActorId();
        if (sources.find(adoptionId, evidenceId).isEmpty()) {
            throw new SuggestionNotFoundException("Preuve", evidenceId);
        }
        Instant now = clock.instant();
        Optional<EvidenceAnalysis> running = analyses.findRunning(tenantId, evidenceId);
        if (running.isPresent()) {
            EvidenceAnalysis current = running.get();
            if (!current.expireIfOverdue(now)) {
                return AnalysisView.of(current);
            }
            analyses.save(current);
        }
        EvidenceAnalysis analysis = analyses.save(
                EvidenceAnalysis.start(UUID.randomUUID(), tenantId, adoptionId, evidenceId, actor, now));
        UUID analysisId = analysis.getId();
        SuggestionPorts.AnalysisExecutor.Admission admitted =
                executor.submit(tenantId, analysisId, () -> run(tenantId, analysisId));
        if (admitted == SuggestionPorts.AnalysisExecutor.Admission.ACCEPTED) {
            return AnalysisView.of(analysis);
        }
        analysis.fail(admitted == SuggestionPorts.AnalysisExecutor.Admission.TENANT_BUSY
                ? AnalysisFailure.TENANT_BUSY : AnalysisFailure.SATURATED, clock.instant());
        return AnalysisView.of(analyses.save(analysis));
    }

    /**
     * Le travail du fil de fond. L'analyse est relue avant d'être close : si elle a été
     * déclarée expirée entre-temps, son résultat ne l'écrase pas.
     */
    void run(UUID tenantId, UUID analysisId) {
        Optional<EvidenceAnalysis> found = analyses.findById(tenantId, analysisId).filter(EvidenceAnalysis::isRunning);
        if (found.isEmpty()) {
            return;
        }
        EvidenceAnalysis started = found.get();
        AnalysisResult result = null;
        try {
            result = suggestions.analyze(started.getAdoptionId(), started.getEvidenceId());
        } catch (RuntimeException failed) {
            // Passerelle IA en panne, preuve retirée entre-temps, document illisible :
            // l'analyse se clôt en échec, l'écran propose de relancer plus tard.
        }
        AnalysisResult outcome = result;
        analyses.findById(tenantId, analysisId).filter(EvidenceAnalysis::isRunning).ifPresent(a -> {
            if (outcome == null) {
                a.fail(AnalysisFailure.ERROR, clock.instant());
            } else {
                a.complete(outcome.outcome(), outcome.proposed(), outcome.tooWeak(), clock.instant());
            }
            analyses.save(a);
        });
    }

    /** L'état d'une analyse ; une orpheline passée son échéance se lit expirée. */
    public AnalysisView get(UUID analysisId) {
        UUID tenantId = tenants.requireTenantId();
        EvidenceAnalysis analysis = analyses.findById(tenantId, analysisId)
                .orElseThrow(() -> new SuggestionNotFoundException("Analyse", analysisId));
        if (analysis.expireIfOverdue(clock.instant())) {
            analysis = analyses.save(analysis);
        }
        return AnalysisView.of(analysis);
    }

    /**
     * Les analyses encore en cours des preuves de cette adoption : l'espace de la norme
     * les montre « en cours » même après un rechargement de la page.
     */
    public List<AnalysisView> running(UUID adoptionId) {
        UUID tenantId = tenants.requireTenantId();
        Instant now = clock.instant();
        return analyses.findRunningByAdoption(tenantId, adoptionId).stream()
                .filter(a -> {
                    if (a.expireIfOverdue(now)) {
                        analyses.save(a);
                        return false;
                    }
                    return true;
                })
                .sorted(Comparator.comparing(EvidenceAnalysis::getStartedAt).reversed())
                .map(AnalysisView::of)
                .toList();
    }
}
