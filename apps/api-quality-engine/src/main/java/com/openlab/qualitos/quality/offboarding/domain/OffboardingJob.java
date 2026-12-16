package com.openlab.qualitos.quality.offboarding.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Un travail de fin de contrat exécuté par le moteur pour un client désigné :
 * la construction de son archive d'export, ou l'effacement de ses données.
 *
 * <p>Le travail démarre {@link Status#RUNNING} et se termine une seule fois,
 * {@link Status#DONE} avec son résultat ou {@link Status#FAILED} avec sa
 * cause. Un effacement peut enregistrer ses étapes au fil de l'eau
 * ({@link #recordPurgeProgress}) : relancé après un échec, il reprend ce qui
 * est déjà fait au lieu de le recompter à zéro.
 */
public final class OffboardingJob {

    /** Ce que fait le travail. */
    public enum Kind { EXPORT, PURGE }

    /** Où en est le travail. */
    public enum Status { RUNNING, DONE, FAILED }

    static final int MAX_REASON = 500;

    private final UUID id;
    private final UUID targetTenantId;
    private final Kind kind;
    private final String actor;
    private final Instant startedAt;
    private Status status;
    private Instant finishedAt;
    private String failureReason;
    private ExportReceipt export;
    private PurgeReport purge;

    private OffboardingJob(UUID id, UUID targetTenantId, Kind kind, String actor, Instant startedAt,
                           Status status, Instant finishedAt, String failureReason,
                           ExportReceipt export, PurgeReport purge) {
        this.id = Objects.requireNonNull(id, "id");
        this.targetTenantId = Objects.requireNonNull(targetTenantId, "targetTenantId");
        this.kind = Objects.requireNonNull(kind, "kind");
        this.actor = actor;
        this.startedAt = Objects.requireNonNull(startedAt, "startedAt");
        this.status = Objects.requireNonNull(status, "status");
        this.finishedAt = finishedAt;
        this.failureReason = failureReason;
        this.export = export;
        this.purge = purge;
    }

    public static OffboardingJob start(UUID id, UUID targetTenantId, Kind kind, String actor, Instant now) {
        return new OffboardingJob(id, targetTenantId, kind, actor, now, Status.RUNNING, null, null, null, null);
    }

    public static OffboardingJob restore(UUID id, UUID targetTenantId, Kind kind, String actor, Instant startedAt,
                                         Status status, Instant finishedAt, String failureReason,
                                         ExportReceipt export, PurgeReport purge) {
        return new OffboardingJob(id, targetTenantId, kind, actor, startedAt, status, finishedAt, failureReason,
                export, purge);
    }

    public void completeExport(ExportReceipt receipt, Instant now) {
        requireRunning(Kind.EXPORT);
        this.export = Objects.requireNonNull(receipt, "receipt");
        finish(Status.DONE, now);
    }

    /** Enregistre l'avancement d'un effacement sans le terminer. */
    public void recordPurgeProgress(PurgeReport progress) {
        requireRunning(Kind.PURGE);
        this.purge = Objects.requireNonNull(progress, "progress");
    }

    public void completePurge(PurgeReport report, Instant now) {
        requireRunning(Kind.PURGE);
        if (!Objects.requireNonNull(report, "report").complete()) {
            throw new OffboardingStateException("un effacement ne se termine qu'une fois toutes ses étapes faites");
        }
        this.purge = report;
        finish(Status.DONE, now);
    }

    public void fail(String reason, Instant now) {
        if (status != Status.RUNNING) {
            throw new OffboardingStateException("le travail " + id + " est déjà terminé");
        }
        String r = reason == null || reason.isBlank() ? "cause inconnue" : reason;
        this.failureReason = r.length() > MAX_REASON ? r.substring(0, MAX_REASON) : r;
        finish(Status.FAILED, now);
    }

    private void requireRunning(Kind expected) {
        if (kind != expected) {
            throw new OffboardingStateException("le travail " + id + " n'est pas un travail " + expected);
        }
        if (status != Status.RUNNING) {
            throw new OffboardingStateException("le travail " + id + " est déjà terminé");
        }
    }

    private void finish(Status end, Instant now) {
        this.status = end;
        this.finishedAt = Objects.requireNonNull(now, "now");
    }

    public boolean running() { return status == Status.RUNNING; }
    public boolean done() { return status == Status.DONE; }

    public UUID id() { return id; }
    public UUID targetTenantId() { return targetTenantId; }
    public Kind kind() { return kind; }
    public String actor() { return actor; }
    public Instant startedAt() { return startedAt; }
    public Status status() { return status; }
    public Instant finishedAt() { return finishedAt; }
    public String failureReason() { return failureReason; }
    public ExportReceipt export() { return export; }
    public PurgeReport purge() { return purge; }
}
