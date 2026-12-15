package com.openlab.qualitos.quality.offboarding.application;

import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.quality.offboarding.domain.OffboardingJob;
import com.openlab.qualitos.quality.offboarding.domain.OffboardingJobRepository;
import com.openlab.qualitos.quality.offboarding.domain.OffboardingStateException;
import com.openlab.qualitos.quality.offboarding.domain.PurgeReport;

import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.regex.Pattern;

/**
 * La part du moteur dans la fin de contrat d'un client (ADR 0163) : construire
 * son archive d'export, effacer ses données, sceller le certificat
 * d'effacement.
 *
 * <p>Export et effacement s'exécutent en tâche de fond : ils durent plus
 * longtemps qu'une requête HTTP n'est tenue ouverte par l'ingress, et le jeton
 * de l'éditeur qui les a déclenchés expire avant eux. L'appelant (api-core)
 * suit leur état. Ni la règle des trente jours ni la saisie du nom du client
 * ne sont vérifiées ici : elles appartiennent à l'agrégat de fin de contrat
 * d'api-core, qui seul les connaît. Le moteur exige seulement, avant
 * d'effacer, qu'un export ait abouti.
 */
public class OffboardingService {

    /** Contexte de signature du manifeste d'export (suite hybride Ed25519 + ML-DSA-65). */
    public static final String MANIFEST_CONTEXT = "audit-report";
    /** Contexte de signature du certificat d'effacement. */
    public static final String CERTIFICATE_CONTEXT = "certificate";
    static final Duration LINK_TTL = Duration.ofMinutes(15);
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");

    private final OffboardingJobRepository jobs;
    private final OffboardingPorts.Staging staging;
    private final OffboardingPorts.TenantArchive archive;
    private final OffboardingPorts.TenantDataEraser dataEraser;
    private final OffboardingPorts.TenantFilesEraser filesEraser;
    private final OffboardingPorts.RagCollectionEraser ragEraser;
    private final OffboardingPorts.ArchiveLink archiveLink;
    private final OffboardingPorts.CertificateAnchor anchor;
    private final OffboardingPorts.ActorProvider actors;
    private final HybridSignatureService signer;
    private final Executor executor;
    private final Clock clock;

    public OffboardingService(OffboardingJobRepository jobs,
                              OffboardingPorts.Staging staging,
                              OffboardingPorts.TenantArchive archive,
                              OffboardingPorts.TenantDataEraser dataEraser,
                              OffboardingPorts.TenantFilesEraser filesEraser,
                              OffboardingPorts.RagCollectionEraser ragEraser,
                              OffboardingPorts.ArchiveLink archiveLink,
                              OffboardingPorts.CertificateAnchor anchor,
                              OffboardingPorts.ActorProvider actors,
                              HybridSignatureService signer,
                              Executor executor,
                              Clock clock) {
        this.jobs = jobs;
        this.staging = staging;
        this.archive = archive;
        this.dataEraser = dataEraser;
        this.filesEraser = filesEraser;
        this.ragEraser = ragEraser;
        this.archiveLink = archiveLink;
        this.anchor = anchor;
        this.actors = actors;
        this.signer = signer;
        this.executor = executor;
        this.clock = clock;
    }

    // ------------------------------------------------------------ export

    /**
     * Lance la construction de l'archive. {@code satellitePart} est la part
     * d'api-core (ses tables, le logo, la part du hub IoT) : un ZIP dont les
     * entrées sont recopiées dans l'archive finale.
     */
    public OffboardingJob startExport(UUID tenantId, InputStream satellitePart) {
        requireTenant(tenantId);
        jobs.findLatest(tenantId, OffboardingJob.Kind.PURGE).ifPresent(j -> {
            throw new OffboardingStateException("un effacement de ce client a été engagé : plus d'export possible");
        });
        jobs.findLatest(tenantId, OffboardingJob.Kind.EXPORT).filter(OffboardingJob::running).ifPresent(j -> {
            throw new OffboardingStateException("un export de ce client est déjà en cours");
        });
        Path staged = staging.stage(satellitePart);
        OffboardingJob job = jobs.save(OffboardingJob.start(UUID.randomUUID(), tenantId,
                OffboardingJob.Kind.EXPORT, actors.currentActor(), Instant.now(clock)));
        executor.execute(() -> runExport(job, staged));
        return job;
    }

    void runExport(OffboardingJob job, Path staged) {
        try {
            job.completeExport(archive.build(job.targetTenantId(), staged, job.startedAt()), Instant.now(clock));
        } catch (RuntimeException e) {
            job.fail(e.getMessage(), Instant.now(clock));
        } finally {
            staging.discard(staged);
            jobs.save(job);
        }
    }

    public Optional<OffboardingJob> latest(UUID tenantId, OffboardingJob.Kind kind) {
        requireTenant(tenantId);
        return jobs.findLatest(tenantId, kind);
    }

    /** Un lien de téléchargement de la dernière archive, tant qu'aucun effacement ne l'a emportée. */
    public ArchiveLinkView exportLink(UUID tenantId) {
        OffboardingJob export = jobs.findLatest(tenantId, OffboardingJob.Kind.EXPORT)
                .filter(OffboardingJob::done)
                .orElseThrow(() -> new OffboardingStateException("aucune archive d'export prête pour ce client"));
        jobs.findLatest(tenantId, OffboardingJob.Kind.PURGE)
                .filter(p -> p.purge() != null && p.purge().filesDone())
                .ifPresent(p -> {
                    throw new OffboardingStateException("l'archive d'export a été effacée avec les données du client");
                });
        Instant now = Instant.now(clock);
        URL url = archiveLink.link(export.export().archiveKey(), LINK_TTL,
                "qualitos-export-" + tenantId + ".zip");
        return new ArchiveLinkView(url.toString(), now.plus(LINK_TTL));
    }

    /** Un lien de téléchargement et son échéance. */
    public record ArchiveLinkView(String url, Instant expiresAt) {
    }

    // ------------------------------------------------------------ effacement

    /** Lance l'effacement ; un effacement précédent qui a échoué est repris où il s'est arrêté. */
    public OffboardingJob startPurge(UUID tenantId) {
        requireTenant(tenantId);
        jobs.findLatest(tenantId, OffboardingJob.Kind.EXPORT).filter(OffboardingJob::done).orElseThrow(() ->
                new OffboardingStateException("aucun export abouti : on n'efface pas ce qui n'a pas été remis"));
        Optional<OffboardingJob> previous = jobs.findLatest(tenantId, OffboardingJob.Kind.PURGE);
        if (previous.isPresent() && previous.get().running()) {
            throw new OffboardingStateException("un effacement de ce client est déjà en cours");
        }
        if (previous.isPresent() && previous.get().done()) {
            return previous.get();
        }
        PurgeReport resumed = previous.map(OffboardingJob::purge).orElse(PurgeReport.empty());
        OffboardingJob job = OffboardingJob.start(UUID.randomUUID(), tenantId, OffboardingJob.Kind.PURGE,
                actors.currentActor(), Instant.now(clock));
        job.recordPurgeProgress(resumed);
        OffboardingJob saved = jobs.save(job);
        executor.execute(() -> runPurge(saved));
        return saved;
    }

    void runPurge(OffboardingJob job) {
        UUID tenant = job.targetTenantId();
        PurgeReport report = job.purge();
        try {
            if (!report.databaseDone()) {
                OffboardingPorts.DataErasure data = dataEraser.erase(tenant, job.actor());
                report = report.withDatabase(data.deletedRows(), data.auditTrail());
                job.recordPurgeProgress(report);
                jobs.save(job);
            }
            // Toujours rejoué, même après une reprise : un objet déposé entre-temps
            // (ou une archive) ne doit pas survivre. Les comptes s'additionnent.
            OffboardingPorts.FilesErasure files = filesEraser.erase(tenant);
            report = report.filesDone()
                    ? report.withFiles(report.filesDeleted() + files.files(), report.archivesDeleted() + files.archives())
                    : report.withFiles(files.files(), files.archives());
            job.recordPurgeProgress(report);
            jobs.save(job);
            if (!report.ragDone()) {
                report = report.withRag(ragEraser.forget(tenant));
            }
            if (!filesEraser.nothingLeft(tenant)) {
                throw new IllegalStateException("des objets du client subsistent au stockage après l'effacement");
            }
            job.completePurge(report, Instant.now(clock));
        } catch (RuntimeException e) {
            job.recordPurgeProgress(report);
            job.fail(e.getMessage(), Instant.now(clock));
        } finally {
            jobs.save(job);
        }
    }

    // ------------------------------------------------------------ certificat

    /**
     * Signe et ancre l'empreinte du certificat d'effacement rédigé par
     * api-core. Exigé : l'effacement de ce client est terminé.
     */
    public CertificateSeal sealCertificate(UUID tenantId, String sha256Hex) {
        requireTenant(tenantId);
        if (sha256Hex == null || !SHA256.matcher(sha256Hex).matches()) {
            throw new IllegalArgumentException("empreinte SHA-256 attendue en hexadécimal minuscule");
        }
        jobs.findLatest(tenantId, OffboardingJob.Kind.PURGE).filter(OffboardingJob::done).orElseThrow(() ->
                new OffboardingStateException("l'effacement de ce client n'est pas terminé"));
        if (!filesEraser.nothingLeft(tenantId)) {
            throw new OffboardingStateException("des objets du client subsistent au stockage : pas de certificat");
        }
        String envelope = signer.sign(CERTIFICATE_CONTEXT, sha256Hex.getBytes(StandardCharsets.UTF_8)).encode();
        String anchorRef = anchor.anchor(sha256Hex);
        return new CertificateSeal(envelope, anchorRef, Instant.now(clock));
    }

    /** La signature hybride encodée et la référence d'ancrage d'un certificat. */
    public record CertificateSeal(String signatureEnvelope, String anchorRef, Instant sealedAt) {
    }

    // ------------------------------------------------------------ reprise

    /** Au démarrage : un travail resté RUNNING a été interrompu avec le service. */
    public int failInterrupted() {
        int n = 0;
        for (OffboardingJob job : jobs.findRunning()) {
            job.fail("interrompu par un redémarrage du service", Instant.now(clock));
            jobs.save(job);
            n++;
        }
        return n;
    }

    private static void requireTenant(UUID tenantId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("client désigné absent");
        }
    }
}
