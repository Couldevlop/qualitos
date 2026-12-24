package com.openlab.qualitos.quality.nonconformity.photoanalysis.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * La recherche des défauts visibles sur une photo jointe à un écart, menée en
 * arrière-plan par le modèle local.
 *
 * <p>C'est une PROPOSITION : rien n'en sort vers la fiche de l'écart. Invariants :
 * une analyse naît en cours et ne se termine qu'une fois ; aboutie, elle porte sa
 * lecture ; en échec, sa raison ; passé son échéance, une orpheline se déclare expirée.
 */
public final class PhotoAnalysis {

    /** Au-delà, le délai de la passerelle IA est dépassé, ou le moteur a redémarré. */
    public static final Duration DEADLINE = Duration.ofMinutes(15);

    private final UUID id;
    private final UUID tenantId;
    private final UUID ncId;
    private final UUID photoId;
    private final UUID requestedBy;
    private final Instant startedAt;
    private PhotoAnalysisStatus status;
    private PhotoReading reading;
    private PhotoAnalysisFailure failure;
    private Instant finishedAt;

    @SuppressWarnings("java:S107") // une reconstitution reprend chaque colonne, sans détour
    private PhotoAnalysis(UUID id, UUID tenantId, UUID ncId, UUID photoId, UUID requestedBy, Instant startedAt,
                          PhotoAnalysisStatus status, PhotoReading reading, PhotoAnalysisFailure failure,
                          Instant finishedAt) {
        if (id == null || tenantId == null || ncId == null || photoId == null || requestedBy == null
                || startedAt == null || status == null) {
            throw new IllegalArgumentException("Une analyse est complète ou n'est pas");
        }
        if ((status == PhotoAnalysisStatus.RUNNING) != (finishedAt == null)
                || (status == PhotoAnalysisStatus.DONE) != (reading != null)
                || (status == PhotoAnalysisStatus.FAILED) != (failure != null)) {
            throw new IllegalArgumentException("L'état d'une analyse et ce qu'elle porte se répondent");
        }
        this.id = id;
        this.tenantId = tenantId;
        this.ncId = ncId;
        this.photoId = photoId;
        this.requestedBy = requestedBy;
        this.startedAt = startedAt;
        this.status = status;
        this.reading = reading;
        this.failure = failure;
        this.finishedAt = finishedAt;
    }

    public static PhotoAnalysis start(UUID id, UUID tenantId, UUID ncId, UUID photoId, UUID requestedBy,
                                      Instant now) {
        return new PhotoAnalysis(id, tenantId, ncId, photoId, requestedBy, now, PhotoAnalysisStatus.RUNNING,
                null, null, null);
    }

    /** Reconstitution depuis la persistance. */
    @SuppressWarnings("java:S107")
    public static PhotoAnalysis rehydrate(UUID id, UUID tenantId, UUID ncId, UUID photoId, UUID requestedBy,
                                          Instant startedAt, PhotoAnalysisStatus status, PhotoReading reading,
                                          PhotoAnalysisFailure failure, Instant finishedAt) {
        return new PhotoAnalysis(id, tenantId, ncId, photoId, requestedBy, startedAt, status, reading, failure,
                finishedAt);
    }

    public void complete(PhotoReading result, Instant now) {
        requireRunning();
        if (result == null || now == null) {
            throw new IllegalArgumentException("Une analyse aboutie porte sa lecture");
        }
        this.status = PhotoAnalysisStatus.DONE;
        this.reading = result;
        this.finishedAt = now;
    }

    public void fail(PhotoAnalysisFailure why, Instant now) {
        requireRunning();
        if (why == null || now == null) {
            throw new IllegalArgumentException("Une analyse en échec dit pourquoi");
        }
        this.status = PhotoAnalysisStatus.FAILED;
        this.failure = why;
        this.finishedAt = now;
    }

    /** Déclare expirée une orpheline ; vrai si l'analyse vient de passer en échec. */
    public boolean expireIfOverdue(Instant now) {
        if (!isRunning() || !now.isAfter(startedAt.plus(DEADLINE))) {
            return false;
        }
        fail(PhotoAnalysisFailure.EXPIRED, now);
        return true;
    }

    public boolean isRunning() {
        return status == PhotoAnalysisStatus.RUNNING;
    }

    private void requireRunning() {
        if (!isRunning()) {
            throw new IllegalStateException("Cette analyse est déjà terminée");
        }
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getNcId() { return ncId; }
    public UUID getPhotoId() { return photoId; }
    public UUID getRequestedBy() { return requestedBy; }
    public Instant getStartedAt() { return startedAt; }
    public PhotoAnalysisStatus getStatus() { return status; }
    public PhotoReading getReading() { return reading; }
    public PhotoAnalysisFailure getFailure() { return failure; }
    public Instant getFinishedAt() { return finishedAt; }
}
