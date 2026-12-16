package com.openlab.qualitos.core.offboarding.domain;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * La fin de contrat d'un client : l'export de ses données, puis, pas avant
 * trente jours, leur effacement certifié (ADR 0163).
 *
 * <pre>
 * EXPORTING ──▶ EXPORT_READY ──▶ PURGING ──▶ PURGED
 *     │  ▲
 *     ▼  │
 * EXPORT_FAILED
 * </pre>
 *
 * <p>Les invariants vivent ici, pas dans le service (§18.3 règle 1) :
 * <ul>
 *   <li>l'effacement ne commence qu'après un export abouti, et pas avant
 *       {@link #RETENTION} après lui — la date se lit sur une horloge
 *       injectée, jamais sur {@code Instant.now()} ;</li>
 *   <li>il exige la saisie exacte du nom du client ;</li>
 *   <li>le certificat ne se pose qu'une fois les quatre étapes faites.</li>
 * </ul>
 */
public final class Offboarding {

    /** Délai minimal entre l'export abouti et l'effacement. */
    public static final Duration RETENTION = Duration.ofDays(30);
    static final int MAX_REASON = 500;

    /** L'état de la fin de contrat. */
    public enum Status { EXPORTING, EXPORT_FAILED, EXPORT_READY, PURGING, PURGED }

    /** Les étapes de l'effacement, chacune dans un service. */
    public enum Step { QUALITY_ENGINE, IOT_HUB, IDENTITY, CORE }

    private final UUID id;
    private final UUID tenantId;
    private final String tenantName;
    private final String tenantSlug;
    private Status status;
    private Instant exportRequestedAt;
    private UUID exportRequestedBy;
    private Instant exportedAt;
    private Instant purgeNotBefore;
    private String failureReason;
    private ArchiveFacts archive;
    private Instant purgeStartedAt;
    private UUID purgeStartedBy;
    private final Map<Step, StepReport> steps;
    private Instant purgedAt;
    private ErasureCertificate certificate;

    private Offboarding(UUID id, UUID tenantId, String tenantName, String tenantSlug, Status status,
                        Instant exportRequestedAt, UUID exportRequestedBy, Instant exportedAt,
                        Instant purgeNotBefore, String failureReason, ArchiveFacts archive,
                        Instant purgeStartedAt, UUID purgeStartedBy, Map<Step, StepReport> steps,
                        Instant purgedAt, ErasureCertificate certificate) {
        this.id = Objects.requireNonNull(id, "id");
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.tenantName = Objects.requireNonNull(tenantName, "tenantName");
        this.tenantSlug = tenantSlug;
        this.status = Objects.requireNonNull(status, "status");
        this.exportRequestedAt = exportRequestedAt;
        this.exportRequestedBy = exportRequestedBy;
        this.exportedAt = exportedAt;
        this.purgeNotBefore = purgeNotBefore;
        this.failureReason = failureReason;
        this.archive = archive;
        this.purgeStartedAt = purgeStartedAt;
        this.purgeStartedBy = purgeStartedBy;
        this.steps = new EnumMap<>(Step.class);
        if (steps != null) {
            this.steps.putAll(steps);
        }
        this.purgedAt = purgedAt;
        this.certificate = certificate;
    }

    /** Ouvre la fin de contrat : l'export est demandé. */
    public static Offboarding requestExport(UUID id, UUID tenantId, String tenantName, String tenantSlug,
                                            UUID actor, Clock clock) {
        return new Offboarding(id, tenantId, tenantName, tenantSlug, Status.EXPORTING, Instant.now(clock), actor,
                null, null, null, null, null, null, null, null, null);
    }

    public static Offboarding restore(UUID id, UUID tenantId, String tenantName, String tenantSlug, Status status,
                                      Instant exportRequestedAt, UUID exportRequestedBy, Instant exportedAt,
                                      Instant purgeNotBefore, String failureReason, ArchiveFacts archive,
                                      Instant purgeStartedAt, UUID purgeStartedBy, Map<Step, StepReport> steps,
                                      Instant purgedAt, ErasureCertificate certificate) {
        return new Offboarding(id, tenantId, tenantName, tenantSlug, status, exportRequestedAt, exportRequestedBy,
                exportedAt, purgeNotBefore, failureReason, archive, purgeStartedAt, purgeStartedBy, steps, purgedAt,
                certificate);
    }

    // ------------------------------------------------------------ export

    /** Relance un export qui a échoué. */
    public void restartExport(UUID actor, Clock clock) {
        require(Status.EXPORT_FAILED, "relancer l'export");
        this.status = Status.EXPORTING;
        this.exportRequestedAt = Instant.now(clock);
        this.exportRequestedBy = actor;
        this.failureReason = null;
    }

    /** L'archive est prête : le délai avant effacement court à partir de sa date. */
    public void exportSucceeded(ArchiveFacts facts, Instant completedAt) {
        require(Status.EXPORTING, "enregistrer l'archive");
        this.archive = Objects.requireNonNull(facts, "facts");
        this.exportedAt = Objects.requireNonNull(completedAt, "completedAt");
        this.purgeNotBefore = completedAt.plus(RETENTION);
        this.status = Status.EXPORT_READY;
    }

    public void exportFailed(String reason) {
        require(Status.EXPORTING, "enregistrer l'échec de l'export");
        String r = reason == null || reason.isBlank() ? "cause inconnue" : reason;
        this.failureReason = r.length() > MAX_REASON ? r.substring(0, MAX_REASON) : r;
        this.status = Status.EXPORT_FAILED;
    }

    // ------------------------------------------------------------ effacement

    /**
     * Autorise l'effacement, ou sa reprise après une étape en échec. Refusé
     * avant {@link #purgeNotBefore()} et sans la saisie exacte du nom.
     *
     * @return vrai si l'effacement commence, faux s'il reprend
     */
    public boolean startPurge(String typedName, UUID actor, Clock clock) {
        if (status != Status.EXPORT_READY && status != Status.PURGING) {
            throw new OffboardingStateException("l'effacement exige un export abouti (état actuel : " + status + ")");
        }
        if (typedName == null || !typedName.trim().equals(tenantName.trim())) {
            throw new TenantNameMismatchException();
        }
        Instant now = Instant.now(clock);
        if (now.isBefore(purgeNotBefore)) {
            throw new PurgeTooEarlyException(purgeNotBefore);
        }
        if (status == Status.PURGING) {
            this.failureReason = null;
            return false;
        }
        this.status = Status.PURGING;
        this.purgeStartedAt = now;
        this.purgeStartedBy = actor;
        return true;
    }

    /** Une étape de l'effacement a échoué : l'état reste PURGING, la cause s'affiche jusqu'à la reprise. */
    public void purgeStepFailed(String reason) {
        require(Status.PURGING, "enregistrer l'échec d'une étape d'effacement");
        String r = reason == null || reason.isBlank() ? "cause inconnue" : reason;
        this.failureReason = r.length() > MAX_REASON ? r.substring(0, MAX_REASON) : r;
    }

    public boolean stepDone(Step step) {
        return steps.containsKey(step);
    }

    /** Une étape terminée ; elle ne se réécrit pas. */
    public void recordStep(Step step, StepReport report) {
        require(Status.PURGING, "enregistrer une étape d'effacement");
        Objects.requireNonNull(report, "report");
        if (steps.containsKey(step)) {
            throw new OffboardingStateException("l'étape " + step + " est déjà enregistrée");
        }
        steps.put(step, report);
    }

    public boolean allStepsDone() {
        return steps.size() == Step.values().length;
    }

    /** Pose le certificat d'effacement : la fin de contrat est close. */
    public void purged(ErasureCertificate issued, Instant at) {
        require(Status.PURGING, "poser le certificat");
        if (!allStepsDone()) {
            throw new OffboardingStateException("le certificat ne se pose qu'une fois toutes les étapes faites");
        }
        this.certificate = Objects.requireNonNull(issued, "issued");
        this.purgedAt = Objects.requireNonNull(at, "at");
        this.status = Status.PURGED;
    }

    private void require(Status expected, String what) {
        if (status != expected) {
            throw new OffboardingStateException("impossible de " + what + " dans l'état " + status);
        }
    }

    public UUID id() { return id; }
    public UUID tenantId() { return tenantId; }
    public String tenantName() { return tenantName; }
    public String tenantSlug() { return tenantSlug; }
    public Status status() { return status; }
    public Instant exportRequestedAt() { return exportRequestedAt; }
    public UUID exportRequestedBy() { return exportRequestedBy; }
    public Instant exportedAt() { return exportedAt; }
    public Instant purgeNotBefore() { return purgeNotBefore; }
    public String failureReason() { return failureReason; }
    public ArchiveFacts archive() { return archive; }
    public Instant purgeStartedAt() { return purgeStartedAt; }
    public UUID purgeStartedBy() { return purgeStartedBy; }
    public Map<Step, StepReport> steps() { return Collections.unmodifiableMap(steps); }
    public Instant purgedAt() { return purgedAt; }
    public ErasureCertificate certificate() { return certificate; }
}
