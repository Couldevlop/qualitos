package com.openlab.qualitos.quality.offboarding.application;

import com.openlab.qualitos.quality.offboarding.domain.ExportReceipt;
import com.openlab.qualitos.quality.offboarding.domain.PurgeReport;

import java.io.InputStream;
import java.net.URL;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Les ports sortants de la fin de contrat, déclarés par le service qui s'en
 * sert (§18.3 règle 3) et réalisés dans {@code infrastructure}.
 */
public final class OffboardingPorts {

    private OffboardingPorts() {
    }

    /** Dépose temporairement la part d'export envoyée par api-core. */
    public interface Staging {
        Path stage(InputStream body);

        void discard(Path staged);
    }

    /** Construit l'archive complète du client et la dépose au stockage objet. */
    public interface TenantArchive {
        ExportReceipt build(UUID tenantId, Path satellitePart, Instant generatedAt);
    }

    /** Efface les lignes du client en base, piste d'audit comprise, en une transaction. */
    public interface TenantDataEraser {
        DataErasure erase(UUID tenantId, String actor);
    }

    /** Le résultat de l'effacement en base. */
    public record DataErasure(Map<String, Long> deletedRows, PurgeReport.AuditTrailErasure auditTrail) {
    }

    /** Efface les fichiers du client et ses archives d'export ; vérifie qu'il n'en reste aucun. */
    public interface TenantFilesEraser {
        FilesErasure erase(UUID tenantId);

        /** Vrai s'il ne reste aucun objet sous les préfixes du client. */
        boolean nothingLeft(UUID tenantId);
    }

    /** Le résultat de l'effacement des fichiers. */
    public record FilesErasure(long files, long archives) {
    }

    /** Supprime la collection vectorielle du client dans ai-service ; rend son nom. */
    public interface RagCollectionEraser {
        String forget(UUID tenantId);
    }

    /** Un lien de téléchargement temporaire de l'archive. */
    public interface ArchiveLink {
        URL link(String archiveKey, Duration ttl, String filename);
    }

    /** Ancre une empreinte de certificat ; rend la référence d'ancrage. */
    public interface CertificateAnchor {
        String anchor(String sha256Hex);
    }

    /** L'acteur de la requête en cours (sujet du jeton). */
    public interface ActorProvider {
        String currentActor();
    }
}
