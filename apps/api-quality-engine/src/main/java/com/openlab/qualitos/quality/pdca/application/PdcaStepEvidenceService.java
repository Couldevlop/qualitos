package com.openlab.qualitos.quality.pdca.application;

import com.openlab.qualitos.quality.pdca.domain.EvidenceFile;
import com.openlab.qualitos.quality.pdca.domain.EvidenceQuota;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycle;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleNotFoundException;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleRepository;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidence;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidenceNotFoundException;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidenceRepository;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Preuves jointes aux étapes d'un cycle PDCA (§3.1, ADR 0061 et 0179).
 *
 * <p>Une étape déclarée faite sans document ne prouve rien : elle affirme. Les
 * bornes sont dans le domaine ({@link EvidenceFile}, {@link EvidenceQuota}), le
 * verrou d'état sur le cycle. Remplacer se fait en deux gestes — retirer, puis
 * reverser — et les deux se consignent.
 */
public class PdcaStepEvidenceService {

    /** Durée de vie des liens de lecture. */
    static final Duration READ_URL_TTL = Duration.ofMinutes(15);

    private final PdcaStepEvidenceRepository evidences;
    private final PdcaCycleRepository cycles;
    private final EvidenceStoragePort storage;
    private final EvidenceAuditPort audit;
    private final TenantProvider tenants;
    private final Clock clock;

    public PdcaStepEvidenceService(PdcaStepEvidenceRepository evidences, PdcaCycleRepository cycles,
                                   EvidenceStoragePort storage, EvidenceAuditPort audit,
                                   TenantProvider tenants, Clock clock) {
        this.evidences = evidences;
        this.cycles = cycles;
        this.storage = storage;
        this.audit = audit;
        this.tenants = tenants;
        this.clock = clock;
    }

    /** Pièces de TOUTES les étapes du cycle, en un appel : l'écran les range par étape. */
    public List<PdcaStepEvidenceDto.ListItem> listForCycle(UUID cycleId) {
        UUID tenantId = tenants.requireTenantId();
        storage.requireAvailable();
        loadCycle(cycleId, tenantId); // 404 si le cycle est absent ou d'un autre client
        return evidences.findForCycle(tenantId, cycleId).stream()
                .map(e -> toListItem(e, storage.readUrl(e.objectKey(), READ_URL_TTL)))
                .toList();
    }

    /**
     * Dépôt d'une pièce sur UNE étape du cycle. L'étape est relue dans le cycle,
     * lui-même filtré par client : celle d'un autre cycle est un 404, pas un 403
     * (OWASP A01).
     */
    public PdcaStepEvidenceDto.Response upload(UUID cycleId, UUID stepId, String contentType,
                                               String originalFilename, byte[] content,
                                               UUID uploadedBy) {
        UUID tenantId = tenants.requireTenantId();
        storage.requireAvailable();
        PdcaCycle cycle = loadForUpdate(cycleId, tenantId);
        cycle.requireOpenForEvidence();
        cycle.requireStep(stepId);

        EvidenceFile file = EvidenceFile.accept(contentType, originalFilename, content);
        EvidenceQuota.requireRoomOnStep(evidences.countOnStep(tenantId, stepId));
        EvidenceQuota.requireRoomOnCycle(evidences.sumSizeBytes(tenantId, cycleId), content.length);

        // La clé est construite à partir d'identifiants tenus par la plateforme,
        // jamais du nom fourni par le client : aucune remontée de chemin possible.
        String key = "tenants/" + tenantId + "/pdca/" + cycleId + "/steps/" + stepId
                + "/" + UUID.randomUUID() + "." + file.extension();

        // Métadonnées d'abord, binaire ensuite : si le put échoue, la transaction
        // annule la ligne et rien n'est écrit. L'ordre inverse laisserait un
        // binaire orphelin, invisible et facturé.
        PdcaStepEvidence saved = evidences.add(new PdcaStepEvidence(null, tenantId, cycleId, stepId, key,
                file.contentType(), content.length, file.originalFilename(), uploadedBy, clock.instant()));
        storage.put(key, file.contentType(), content);
        audit.record(uploadedBy, "pdca.step-evidence.uploaded", saved,
                "Preuve versée à l'étape " + stepId + " du cycle PDCA " + cycleId);
        return toResponse(saved);
    }

    /**
     * Retrait d'une pièce. L'étape est vérifiée pour ce cycle, et la pièce pour
     * cette étape : l'identifiant d'une pièce versée ailleurs ne la fait pas
     * disparaître d'un cycle voisin.
     */
    public void delete(UUID cycleId, UUID stepId, UUID evidenceId, UUID removedBy) {
        UUID tenantId = tenants.requireTenantId();
        storage.requireAvailable();
        PdcaCycle cycle = loadForUpdate(cycleId, tenantId);
        cycle.requireOpenForEvidence();
        cycle.requireStep(stepId);

        PdcaStepEvidence evidence = evidences.findOnStep(evidenceId, tenantId, stepId)
                .orElseThrow(() -> new PdcaStepEvidenceNotFoundException(evidenceId));

        // Symétrique du dépôt : si la suppression du binaire échoue, la
        // transaction rétablit la ligne plutôt que de pointer vers un objet disparu.
        evidences.delete(evidence);
        storage.delete(evidence.objectKey());
        // Le retrait est la seule opération qui fait disparaître une preuve d'un
        // dossier d'audit : sans trace, le cycle ne dirait plus ce qu'il a porté.
        audit.record(removedBy, "pdca.step-evidence.removed", evidence,
                "Preuve retirée de l'étape " + stepId + " du cycle PDCA " + cycleId);
    }

    private PdcaCycle loadCycle(UUID cycleId, UUID tenantId) {
        return cycles.findByIdAndTenantId(cycleId, tenantId)
                .orElseThrow(() -> new PdcaCycleNotFoundException(cycleId));
    }

    /** Les plafonds se comptent sur le cycle entier : c'est lui qu'on retient, pas l'étape. */
    private PdcaCycle loadForUpdate(UUID cycleId, UUID tenantId) {
        return cycles.findForUpdate(cycleId, tenantId)
                .orElseThrow(() -> new PdcaCycleNotFoundException(cycleId));
    }

    private static PdcaStepEvidenceDto.Response toResponse(PdcaStepEvidence e) {
        return new PdcaStepEvidenceDto.Response(
                e.id(), e.cycleId(), e.stepId(), e.contentType(), e.sizeBytes(),
                e.originalFilename(), e.uploadedBy(), e.createdAt());
    }

    private static PdcaStepEvidenceDto.ListItem toListItem(PdcaStepEvidence e, String url) {
        return new PdcaStepEvidenceDto.ListItem(
                e.id(), e.cycleId(), e.stepId(), e.contentType(), e.sizeBytes(),
                e.originalFilename(), e.uploadedBy(), e.createdAt(), url);
    }
}
