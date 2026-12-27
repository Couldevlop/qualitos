package com.openlab.qualitos.quality.pdca.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port de persistance des pièces d'étape. */
public interface PdcaStepEvidenceRepository {

    /** Toutes les pièces d'un cycle, dans l'ordre du versement. */
    List<PdcaStepEvidence> findForCycle(UUID tenantId, UUID cycleId);

    Optional<PdcaStepEvidence> findOnStep(UUID id, UUID tenantId, UUID stepId);

    /**
     * Retient la ligne de l'étape jusqu'à la fin de la transaction : le compte et
     * l'ajout de deux dépôts simultanés passent l'un après l'autre.
     */
    void lockStep(UUID tenantId, UUID stepId);

    long countOnStep(UUID tenantId, UUID stepId);

    /** Poids déjà versé au cycle. */
    long sumSizeBytes(UUID tenantId, UUID cycleId);

    /** Enregistre une pièce neuve et la rend avec son identifiant. */
    PdcaStepEvidence add(PdcaStepEvidence evidence);

    void delete(PdcaStepEvidence evidence);
}
