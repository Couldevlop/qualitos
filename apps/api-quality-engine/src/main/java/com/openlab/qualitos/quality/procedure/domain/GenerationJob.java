package com.openlab.qualitos.quality.procedure.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Une génération de procédure par l'IA, menée en arrière-plan (ADR 0166).
 *
 * <p>Elle naît EN_COURS et n'en sort qu'une fois : TERMINEE avec la procédure créée,
 * ou ECHEC avec le refus qu'aurait rendu l'appel synchrone. Elle porte une échéance :
 * passée, une tâche encore en cours est une orpheline (le moteur a redémarré pendant
 * la rédaction) et passe en ECHEC. Aucune tâche ne reste donc en cours pour toujours.
 *
 * <p>Seul son demandeur la lit, chez son client : pour tout autre, elle n'existe pas.
 */
public final class GenerationJob {

    /**
     * La durée au-delà de laquelle une tâche en cours est tenue pour orpheline. Elle
     * dépasse la somme des appels d'une rédaction (GED, web, filtrage, modèle), chacun
     * borné par le délai de lecture de la passerelle (260 s par défaut).
     */
    public static final Duration MAX_DURATION = Duration.ofMinutes(20);

    private final UUID id;
    private final UUID tenantId;
    private final UUID requestedBy;
    private final Instant startedAt;
    private final Instant deadline;
    private final long lockVersion;
    private GenerationStatus status;
    private UUID procedureId;
    private GenerationFailure failure;
    private Instant finishedAt;

    private GenerationJob(UUID id, UUID tenantId, UUID requestedBy, GenerationStatus status, UUID procedureId,
                          GenerationFailure failure, Instant startedAt, Instant deadline, Instant finishedAt,
                          long lockVersion) {
        this.id = Objects.requireNonNull(id, "id");
        this.tenantId = Objects.requireNonNull(tenantId, "client");
        this.requestedBy = Objects.requireNonNull(requestedBy, "demandeur");
        this.status = Objects.requireNonNull(status, "état");
        this.procedureId = procedureId;
        this.failure = failure;
        this.startedAt = Objects.requireNonNull(startedAt, "début");
        this.deadline = Objects.requireNonNull(deadline, "échéance");
        this.finishedAt = finishedAt;
        this.lockVersion = lockVersion;
    }

    /** Une tâche neuve, en cours, avec son échéance. */
    public static GenerationJob start(UUID id, UUID tenantId, UUID requestedBy, Instant now) {
        return new GenerationJob(id, tenantId, requestedBy, GenerationStatus.EN_COURS, null, null, now,
                now.plus(MAX_DURATION), null, 0);
    }

    /** Relit une tâche enregistrée, telle quelle. */
    public static GenerationJob restore(UUID id, UUID tenantId, UUID requestedBy, GenerationStatus status,
                                        UUID procedureId, GenerationFailure failure, Instant startedAt,
                                        Instant deadline, Instant finishedAt, long lockVersion) {
        return new GenerationJob(id, tenantId, requestedBy, status, procedureId, failure, startedAt, deadline,
                finishedAt, lockVersion);
    }

    /** La procédure est créée : la tâche aboutit. Refusé si elle n'est plus en cours. */
    public void succeed(UUID createdProcedure, Instant now) {
        requireRunning();
        this.procedureId = Objects.requireNonNull(createdProcedure, "procédure");
        this.status = GenerationStatus.TERMINEE;
        this.finishedAt = now;
    }

    /** La rédaction a échoué. Refusé si la tâche n'est plus en cours. */
    public void fail(GenerationFailure why, Instant now) {
        requireRunning();
        this.failure = Objects.requireNonNull(why, "échec");
        this.status = GenerationStatus.ECHEC;
        this.finishedAt = now;
    }

    /**
     * Une tâche en cours dont l'échéance est passée devient ECHEC (interrompue).
     *
     * @return vrai si la tâche vient de changer d'état
     */
    public boolean expireIfOverdue(Instant now) {
        if (status != GenerationStatus.EN_COURS || !now.isAfter(deadline)) {
            return false;
        }
        fail(GenerationFailure.INTERRUPTED, now);
        return true;
    }

    /** Seul le demandeur lit sa tâche. */
    public boolean isRequestedBy(UUID actor) {
        return requestedBy.equals(actor);
    }

    public boolean running() {
        return status == GenerationStatus.EN_COURS;
    }

    private void requireRunning() {
        if (status != GenerationStatus.EN_COURS) {
            throw new ProcedureStateException("Cette génération est déjà terminée.");
        }
    }

    public UUID id() {
        return id;
    }

    public UUID tenantId() {
        return tenantId;
    }

    public UUID requestedBy() {
        return requestedBy;
    }

    public GenerationStatus status() {
        return status;
    }

    /** La procédure créée ; nulle tant que la tâche n'a pas abouti. */
    public UUID procedureId() {
        return procedureId;
    }

    /** Le refus ; nul tant que la tâche n'a pas échoué. */
    public GenerationFailure failure() {
        return failure;
    }

    public Instant startedAt() {
        return startedAt;
    }

    public Instant deadline() {
        return deadline;
    }

    public Instant finishedAt() {
        return finishedAt;
    }

    public long lockVersion() {
        return lockVersion;
    }
}
