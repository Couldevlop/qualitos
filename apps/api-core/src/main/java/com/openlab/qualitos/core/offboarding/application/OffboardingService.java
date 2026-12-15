package com.openlab.qualitos.core.offboarding.application;

import com.openlab.qualitos.core.offboarding.domain.ArchiveFacts;
import com.openlab.qualitos.core.offboarding.domain.ErasureCertificate;
import com.openlab.qualitos.core.offboarding.domain.Offboarding;
import com.openlab.qualitos.core.offboarding.domain.OffboardingRepository;
import com.openlab.qualitos.core.offboarding.domain.OffboardingStateException;
import com.openlab.qualitos.core.offboarding.domain.StepReport;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Orchestre la fin de contrat d'un client (ADR 0163).
 *
 * <p><b>Étape 1, l'export.</b> Le client est d'abord GELÉ : désactivé, ses
 * comptes désactivés et leurs sessions fermées. Sans cela, rien n'empêchait
 * ses utilisateurs d'écrire pendant les trente jours qui suivent, et ce qu'ils
 * auraient écrit aurait été effacé sans jamais avoir été remis. Puis le moteur
 * construit l'archive en tâche de fond ; {@link #sync} en relève le résultat.
 *
 * <p><b>Étape 2, l'effacement</b>, pas avant trente jours, avec second facteur
 * et nom du client saisi. Quatre étapes, chacune enregistrée dès qu'elle est
 * faite : un effacement interrompu reprend où il s'est arrêté au lieu de
 * recompter à zéro ce qui est déjà effacé. Le certificat est rédigé quand les
 * quatre sont faites.
 */
public class OffboardingService {

    /**
     * Après quel délai plus aucune sauvegarde ne contient le client. La
     * sauvegarde tourne chaque nuit à 2 h et supprime ses dossiers par
     * {@code find -mtime +14} (infra/k8s/deps/60-backup.yaml) : un dossier
     * n'est retiré que lorsque son âge, arrondi au jour inférieur, dépasse
     * quatorze jours, soit au passage qui suit ses quinze jours révolus. La
     * dernière sauvegarde prise avant la fin de l'effacement disparaît donc au
     * plus tard seize jours après elle : c'est la borne énoncée.
     */
    public static final Duration BACKUP_RETENTION = Duration.ofDays(16);

    static final List<String> SURVIVORS = List.of(
            "Les factures et leurs lignes, la fiche du client qu'elles désignent (identifiant, nom, identifiant "
                    + "court) et son profil de facturation : conservation légale des pièces comptables (10 ans).",
            "Le journal d'audit de la plateforme (actes de l'éditeur, dont cet export et cet effacement) : en "
                    + "ajout seul (ADR 0109).",
            "Le registre de ces travaux de fin de contrat au moteur qualité, et l'inscription de la levée de la "
                    + "protection de la piste d'audit : identifiant du client, dates, compteurs, acteur.",
            "Le registre d'ancrage Hyperledger Fabric, s'il est activé : il ne porte que l'identifiant du client "
                    + "et des empreintes, et ne peut pas être effacé.",
            "Les sauvegardes quotidiennes des bases prises avant l'effacement, jusqu'à la date indiquée ci-dessus.");

    private final OffboardingRepository repository;
    private final OffboardingPorts.Tenants tenants;
    private final OffboardingPorts.SatellitePart satellite;
    private final OffboardingPorts.QualityEngine engine;
    private final OffboardingPorts.IotHub iot;
    private final OffboardingPorts.Accounts accounts;
    private final OffboardingPorts.CoreData coreData;
    private final OffboardingPorts.SecondFactor secondFactor;
    private final OffboardingPorts.Actor actor;
    private final OffboardingPorts.PlatformJournal journal;
    private final OffboardingPorts.CertificateRenderer renderer;
    private final Clock clock;

    public OffboardingService(OffboardingRepository repository, OffboardingPorts.Tenants tenants,
                              OffboardingPorts.SatellitePart satellite, OffboardingPorts.QualityEngine engine,
                              OffboardingPorts.IotHub iot, OffboardingPorts.Accounts accounts,
                              OffboardingPorts.CoreData coreData, OffboardingPorts.SecondFactor secondFactor,
                              OffboardingPorts.Actor actor, OffboardingPorts.PlatformJournal journal,
                              OffboardingPorts.CertificateRenderer renderer, Clock clock) {
        this.repository = repository;
        this.tenants = tenants;
        this.satellite = satellite;
        this.engine = engine;
        this.iot = iot;
        this.accounts = accounts;
        this.coreData = coreData;
        this.secondFactor = secondFactor;
        this.actor = actor;
        this.journal = journal;
        this.renderer = renderer;
        this.clock = clock;
    }

    public Optional<Offboarding> find(UUID tenantId) {
        return repository.findByTenant(tenantId);
    }

    // ------------------------------------------------------------ export

    public Offboarding startExport(UUID tenantId) {
        // L'archive porte toutes les données du client : second facteur, comme l'effacement.
        if (!secondFactor.presented()) {
            throw new SecondFactorRequiredException();
        }
        OffboardingPorts.TenantFacts tenant = tenants.find(tenantId)
                .orElseThrow(() -> new OffboardingNotFoundException("client inconnu : " + tenantId));
        Optional<Offboarding> existing = repository.findByTenant(tenantId);
        if (existing.isPresent() && existing.get().status() != Offboarding.Status.EXPORT_FAILED) {
            throw new OffboardingStateException("une fin de contrat est déjà engagée pour ce client (état : "
                    + existing.get().status() + ")");
        }
        UUID by = actor.currentUserId();
        if (tenant.active()) {
            tenants.deactivate(tenantId);
        }
        int frozen = accounts.freeze(tenantId);
        Offboarding offboarding = existing.orElse(null);
        if (offboarding == null) {
            offboarding = Offboarding.requestExport(UUID.randomUUID(), tenantId, tenant.name(), tenant.slug(), by,
                    clock);
        } else {
            offboarding.restartExport(by, clock);
        }
        journal.record(OffboardingPorts.OffboardingEvent.EXPORT_REQUESTED, tenantId,
                "Fin de contrat : export demande, client gele (" + tenant.name() + ", " + frozen + " compte(s) "
                        + "desactive(s))",
                null);
        // Le gel est déjà fait : un refus du moteur ne doit pas l'effacer de la
        // mémoire. L'échec est enregistré (EXPORT_FAILED, relançable) au lieu
        // d'être levé, ce qui annulerait le dossier et laisserait des comptes
        // désactivés sans trace.
        try {
            engine.startExport(tenantId, satellite.writerFor(tenantId));
        } catch (RuntimeException e) {
            offboarding.exportFailed(e.getMessage());
        }
        return repository.save(offboarding);
    }

    public OffboardingPorts.DownloadLink exportLink(UUID tenantId) {
        if (!secondFactor.presented()) {
            throw new SecondFactorRequiredException();
        }
        Offboarding offboarding = require(tenantId);
        if (offboarding.status() != Offboarding.Status.EXPORT_READY
                && offboarding.status() != Offboarding.Status.PURGING) {
            throw new OffboardingStateException("aucune archive téléchargeable dans l'état " + offboarding.status());
        }
        return engine.exportLink(tenantId);
    }

    // ------------------------------------------------------------ suivi

    /** Relève l'état des travaux du moteur et, quand tout est effacé, pose le certificat. */
    public Offboarding sync(UUID tenantId) {
        Offboarding offboarding = require(tenantId);
        if (offboarding.status() == Offboarding.Status.EXPORTING) {
            engine.exportJob(tenantId).ifPresent(job -> {
                if (job.status() == OffboardingPorts.JobStatus.DONE) {
                    offboarding.exportSucceeded(job.archive(), job.finishedAt());
                    journal.record(OffboardingPorts.OffboardingEvent.EXPORTED, tenantId,
                            "Fin de contrat : archive d'export prete (" + offboarding.tenantName() + ")",
                            "{\"archiveSha256\":\"" + job.archive().sha256() + "\",\"manifestSha256\":\""
                                    + job.archive().manifestSha256() + "\"}");
                } else if (job.status() == OffboardingPorts.JobStatus.FAILED) {
                    offboarding.exportFailed(job.failureReason());
                }
            });
        }
        if (offboarding.status() == Offboarding.Status.PURGING) {
            collectEngineStep(offboarding);
            if (offboarding.allStepsDone()) {
                issueCertificate(offboarding);
            }
        }
        return repository.save(offboarding);
    }

    private void collectEngineStep(Offboarding offboarding) {
        if (offboarding.stepDone(Offboarding.Step.QUALITY_ENGINE)) {
            return;
        }
        engine.purgeJob(offboarding.tenantId()).ifPresent(job -> {
            if (job.status() == OffboardingPorts.JobStatus.DONE) {
                offboarding.recordStep(Offboarding.Step.QUALITY_ENGINE,
                        new StepReport(job.counts(), job.ragCollection(), job.finishedAt()));
            } else if (job.status() == OffboardingPorts.JobStatus.FAILED) {
                offboarding.purgeStepFailed("moteur qualité : " + job.failureReason());
            }
        });
    }

    // ------------------------------------------------------------ effacement

    /**
     * Autorise puis exécute l'effacement (ou le reprend). Le moteur efface en
     * tâche de fond ; le hub IoT, les comptes et les données d'api-core
     * s'effacent ici, chacun enregistré dès qu'il est fait.
     */
    public Offboarding startPurge(UUID tenantId, String typedName) {
        if (!secondFactor.presented()) {
            throw new SecondFactorRequiredException();
        }
        Offboarding offboarding = require(tenantId);
        UUID by = actor.currentUserId();
        boolean first = offboarding.startPurge(typedName, by, clock);
        repository.save(offboarding);
        if (first) {
            journal.record(OffboardingPorts.OffboardingEvent.PURGE_STARTED, tenantId,
                    "Fin de contrat : effacement confirme (" + offboarding.tenantName() + ")", null);
        }
        try {
            runPurgeSteps(offboarding, tenantId);
        } catch (RuntimeException e) {
            // L'étape en échec est nommée dans le dossier ; les étapes faites restent faites.
            offboarding.purgeStepFailed(e.getMessage());
            repository.save(offboarding);
            throw e;
        }
        if (offboarding.allStepsDone()) {
            issueCertificate(offboarding);
            repository.save(offboarding);
        }
        return offboarding;
    }

    private void runPurgeSteps(Offboarding offboarding, UUID tenantId) {
        if (!offboarding.stepDone(Offboarding.Step.QUALITY_ENGINE)) {
            // Un effacement du moteur encore en cours (ou fini) n'est pas relancé :
            // le moteur refuserait, et la reprise des autres étapes avec lui.
            OffboardingPorts.PurgeJob job = engine.purgeJob(tenantId)
                    .filter(j -> j.status() != OffboardingPorts.JobStatus.FAILED)
                    .orElseGet(() -> engine.startPurge(tenantId));
            if (job.status() == OffboardingPorts.JobStatus.DONE) {
                offboarding.recordStep(Offboarding.Step.QUALITY_ENGINE,
                        new StepReport(job.counts(), job.ragCollection(), job.finishedAt()));
                repository.save(offboarding);
            }
        }
        if (!offboarding.stepDone(Offboarding.Step.IOT_HUB)) {
            Map<String, Long> rows = iot.purge(tenantId);
            offboarding.recordStep(Offboarding.Step.IOT_HUB, new StepReport(rows, null, Instant.now(clock)));
            repository.save(offboarding);
        }
        if (!offboarding.stepDone(Offboarding.Step.IDENTITY)) {
            OffboardingPorts.AccountsErasure erased = accounts.erase(tenantId);
            Map<String, Long> counts = new LinkedHashMap<>();
            counts.put("comptes supprimes", erased.deleted());
            counts.put("comptes deja absents", erased.alreadyAbsent());
            offboarding.recordStep(Offboarding.Step.IDENTITY, new StepReport(counts, null, Instant.now(clock)));
            repository.save(offboarding);
        }
        if (!offboarding.stepDone(Offboarding.Step.CORE)) {
            Map<String, Long> rows = coreData.purge(tenantId);
            offboarding.recordStep(Offboarding.Step.CORE, new StepReport(rows, null, Instant.now(clock)));
            repository.save(offboarding);
        }
    }

    private void issueCertificate(Offboarding offboarding) {
        Instant now = Instant.now(clock);
        Map<String, Map<String, Long>> counts = new LinkedHashMap<>();
        String rag = null;
        for (Offboarding.Step step : Offboarding.Step.values()) {
            StepReport report = offboarding.steps().get(step);
            counts.put(step.name(), report.counts());
            if (step == Offboarding.Step.QUALITY_ENGINE) {
                rag = report.note();
            }
        }
        ArchiveFacts archive = offboarding.archive();
        OffboardingPorts.CertificateContent content = new OffboardingPorts.CertificateContent(
                offboarding.tenantId(), offboarding.tenantName(), offboarding.tenantSlug(), offboarding.exportedAt(),
                archive.sha256(), archive.manifestSha256(), offboarding.purgeStartedAt(), now, counts, rag,
                now.plus(BACKUP_RETENTION), SURVIVORS);
        byte[] pdf = renderer.render(content);
        String sha = sha256(pdf);
        OffboardingPorts.Seal seal = engine.seal(offboarding.tenantId(), sha);
        offboarding.purged(new ErasureCertificate(pdf, sha, seal.signatureEnvelope(), seal.anchorRef(), now), now);
        journal.record(OffboardingPorts.OffboardingEvent.PURGED, offboarding.tenantId(),
                "Fin de contrat : donnees du client effacees, certificat emis (" + offboarding.tenantName() + ")",
                "{\"certificateSha256\":\"" + sha + "\",\"anchorRef\":\"" + seal.anchorRef() + "\"}");
    }

    public ErasureCertificate certificate(UUID tenantId) {
        Offboarding offboarding = require(tenantId);
        if (offboarding.certificate() == null) {
            throw new OffboardingStateException("aucun certificat : l'effacement n'est pas terminé");
        }
        return offboarding.certificate();
    }

    private Offboarding require(UUID tenantId) {
        return repository.findByTenant(tenantId)
                .orElseThrow(() -> new OffboardingNotFoundException("aucune fin de contrat pour ce client"));
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}
