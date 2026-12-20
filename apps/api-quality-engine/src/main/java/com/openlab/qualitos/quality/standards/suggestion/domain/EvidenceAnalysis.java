package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * L'analyse d'une preuve par l'IA, menée en arrière-plan.
 *
 * <p>Mesuré en préproduction : le modèle local sur processeur répond en 51 s pour un
 * document de quelques lignes et en 182 s pour un document de 20 000 caractères, quand
 * l'ingress coupe une requête à 60 s. La demande rend donc tout de suite cette analyse,
 * et l'écran en lit l'état.
 *
 * <p>Invariants portés ici :
 * <ul>
 *   <li>une analyse naît en cours, et ne se termine qu'une fois — aboutie ou en échec ;</li>
 *   <li>une analyse aboutie porte son résultat, une analyse en échec sa raison ;</li>
 *   <li>passé son échéance, une analyse encore en cours est une orpheline : elle se
 *       déclare expirée plutôt que de rester en cours pour toujours.</li>
 * </ul>
 */
public final class EvidenceAnalysis {

    /**
     * Au-delà, une analyse encore en cours n'aboutira plus : le délai de lecture de la
     * passerelle IA (620 s en préproduction) est dépassé, ou le moteur a redémarré.
     */
    public static final Duration DEADLINE = Duration.ofMinutes(15);

    private final UUID id;
    private final UUID tenantId;
    private final UUID adoptionId;
    private final UUID evidenceId;
    private final UUID requestedBy;
    private final Instant startedAt;
    private AnalysisStatus status;
    private AnalysisOutcome outcome;
    private int proposed;
    private int tooWeak;
    private AnalysisFailure failure;
    private Instant finishedAt;

    @SuppressWarnings("java:S107") // une reconstitution reprend chaque colonne, sans détour
    private EvidenceAnalysis(UUID id, UUID tenantId, UUID adoptionId, UUID evidenceId, UUID requestedBy,
                             Instant startedAt, AnalysisStatus status, AnalysisOutcome outcome, int proposed,
                             int tooWeak, AnalysisFailure failure, Instant finishedAt) {
        if (id == null || tenantId == null || adoptionId == null || evidenceId == null || requestedBy == null
                || startedAt == null || status == null) {
            throw new IllegalArgumentException("Une analyse est complète ou n'est pas");
        }
        if ((status == AnalysisStatus.RUNNING) != (finishedAt == null)
                || (status == AnalysisStatus.DONE) != (outcome != null)
                || (status == AnalysisStatus.FAILED) != (failure != null)
                || proposed < 0 || tooWeak < 0) {
            throw new IllegalArgumentException("L'état d'une analyse et ce qu'elle porte se répondent");
        }
        this.id = id;
        this.tenantId = tenantId;
        this.adoptionId = adoptionId;
        this.evidenceId = evidenceId;
        this.requestedBy = requestedBy;
        this.startedAt = startedAt;
        this.status = status;
        this.outcome = outcome;
        this.proposed = proposed;
        this.tooWeak = tooWeak;
        this.failure = failure;
        this.finishedAt = finishedAt;
    }

    /** Une analyse demandée à l'instant, pour cette preuve. */
    public static EvidenceAnalysis start(UUID id, UUID tenantId, UUID adoptionId, UUID evidenceId,
                                         UUID requestedBy, Instant now) {
        return new EvidenceAnalysis(id, tenantId, adoptionId, evidenceId, requestedBy, now,
                AnalysisStatus.RUNNING, null, 0, 0, null, null);
    }

    /** Reconstitution depuis la persistance, sans rejouer les règles de création. */
    @SuppressWarnings("java:S107")
    public static EvidenceAnalysis rehydrate(UUID id, UUID tenantId, UUID adoptionId, UUID evidenceId,
                                             UUID requestedBy, Instant startedAt, AnalysisStatus status,
                                             AnalysisOutcome outcome, int proposed, int tooWeak,
                                             AnalysisFailure failure, Instant finishedAt) {
        return new EvidenceAnalysis(id, tenantId, adoptionId, evidenceId, requestedBy, startedAt, status,
                outcome, proposed, tooWeak, failure, finishedAt);
    }

    /** L'analyse a abouti. */
    public void complete(AnalysisOutcome result, int proposedCount, int tooWeakCount, Instant now) {
        requireRunning();
        if (result == null || proposedCount < 0 || tooWeakCount < 0 || now == null) {
            throw new IllegalArgumentException("Une analyse aboutie dit ce qu'elle a donné");
        }
        this.status = AnalysisStatus.DONE;
        this.outcome = result;
        this.proposed = proposedCount;
        this.tooWeak = tooWeakCount;
        this.finishedAt = now;
    }

    /** L'analyse n'a pas abouti. */
    public void fail(AnalysisFailure why, Instant now) {
        requireRunning();
        if (why == null || now == null) {
            throw new IllegalArgumentException("Une analyse en échec dit pourquoi");
        }
        this.status = AnalysisStatus.FAILED;
        this.failure = why;
        this.finishedAt = now;
    }

    /** Encore en cours passé son échéance : elle n'aboutira plus. */
    public boolean expiredAt(Instant now) {
        return status == AnalysisStatus.RUNNING && now.isAfter(startedAt.plus(DEADLINE));
    }

    /**
     * Déclare expirée une analyse orpheline.
     *
     * @return vrai si l'analyse vient de passer en échec ; faux si elle est encore dans
     *         son délai ou déjà terminée
     */
    public boolean expireIfOverdue(Instant now) {
        if (!expiredAt(now)) {
            return false;
        }
        fail(AnalysisFailure.EXPIRED, now);
        return true;
    }

    public boolean isRunning() {
        return status == AnalysisStatus.RUNNING;
    }

    private void requireRunning() {
        if (status != AnalysisStatus.RUNNING) {
            throw new SuggestionStateException("Cette analyse est déjà terminée");
        }
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getAdoptionId() { return adoptionId; }
    public UUID getEvidenceId() { return evidenceId; }
    public UUID getRequestedBy() { return requestedBy; }
    public Instant getStartedAt() { return startedAt; }
    public AnalysisStatus getStatus() { return status; }
    public AnalysisOutcome getOutcome() { return outcome; }
    public int getProposed() { return proposed; }
    public int getTooWeak() { return tooWeak; }
    public AnalysisFailure getFailure() { return failure; }
    public Instant getFinishedAt() { return finishedAt; }
}
