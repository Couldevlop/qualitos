package com.openlab.qualitos.core.offboarding.application;

import com.openlab.qualitos.core.offboarding.domain.ArchiveFacts;

import java.io.IOException;
import java.io.OutputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Les ports sortants de la fin de contrat, déclarés par le service qui s'en sert (§18.3 règle 3). */
public final class OffboardingPorts {

    private OffboardingPorts() {
    }

    /** Ce qu'on sait du client. */
    public record TenantFacts(UUID id, String name, String slug, boolean active) {
    }

    /** L'annuaire des clients. */
    public interface Tenants {
        Optional<TenantFacts> find(UUID tenantId);

        /** Désactive le client (et le consigne au journal de la plateforme). */
        void deactivate(UUID tenantId);
    }

    /** Écrit une part d'export (ZIP) dans un flux. */
    @FunctionalInterface
    public interface PartWriter {
        void writeTo(OutputStream out) throws IOException;
    }

    /** La part d'export qui ne vit pas au moteur : tables d'api-core, logo, hub IoT. */
    public interface SatellitePart {
        PartWriter writerFor(UUID tenantId);
    }

    /** État d'un travail du moteur. */
    public enum JobStatus { RUNNING, DONE, FAILED }

    /** Un travail d'export du moteur. */
    public record ExportJob(JobStatus status, Instant finishedAt, String failureReason, ArchiveFacts archive) {
    }

    /** Un travail d'effacement du moteur. */
    public record PurgeJob(JobStatus status, Instant finishedAt, String failureReason, Map<String, Long> counts,
                           String ragCollection) {
    }

    /** Un lien de téléchargement temporaire. */
    public record DownloadLink(String url, Instant expiresAt) {
    }

    /** Le scellement d'un certificat : signature hybride et ancrage. */
    public record Seal(String signatureEnvelope, String anchorRef) {
    }

    /** Le moteur qualité, appelé avec le jeton de l'éditeur. */
    public interface QualityEngine {
        ExportJob startExport(UUID tenantId, PartWriter satellitePart);

        Optional<ExportJob> exportJob(UUID tenantId);

        DownloadLink exportLink(UUID tenantId);

        PurgeJob startPurge(UUID tenantId);

        Optional<PurgeJob> purgeJob(UUID tenantId);

        Seal seal(UUID tenantId, String sha256Hex);
    }

    /** Le hub IoT : efface les données du client, rend les lignes effacées par table. */
    public interface IotHub {
        Map<String, Long> purge(UUID tenantId);
    }

    /** Les comptes du client chez le fournisseur d'identité. */
    public interface Accounts {
        /** Désactive les comptes et ferme leurs sessions ; rend le nombre de comptes. */
        int freeze(UUID tenantId);

        /** Supprime les comptes ; rend le nombre de comptes supprimés et déjà absents. */
        AccountsErasure erase(UUID tenantId);
    }

    /** Résultat de la suppression des comptes. */
    public record AccountsErasure(long deleted, long alreadyAbsent) {
    }

    /** Les données du client dans api-core. */
    public interface CoreData {
        /** Efface les lignes du client, factures et profil de facturation exceptés ; rend les lignes par table. */
        Map<String, Long> purge(UUID tenantId);
    }

    /** La preuve d'un second facteur dans le jeton de la requête. */
    public interface SecondFactor {
        boolean presented();
    }

    /** L'acteur de la requête. */
    public interface Actor {
        UUID currentUserId();
    }

    /** Le journal de la plateforme (ADR 0109). */
    public interface PlatformJournal {
        void record(OffboardingEvent event, UUID tenantId, String summary, String payloadJson);
    }

    /** Les actes de fin de contrat inscrits au journal de la plateforme. */
    public enum OffboardingEvent { EXPORT_REQUESTED, EXPORTED, PURGE_STARTED, PURGED }

    /** Le rendu PDF du certificat. */
    public interface CertificateRenderer {
        byte[] render(CertificateContent content);
    }

    /** Ce que le certificat énonce. */
    public record CertificateContent(UUID tenantId, String tenantName, String tenantSlug, Instant exportedAt,
                                     String archiveSha256, String manifestSha256, Instant purgeStartedAt,
                                     Instant completedAt, Map<String, Map<String, Long>> countsByStep,
                                     String ragCollection, Instant backupsExpireAfter, List<String> survivors) {
    }
}
