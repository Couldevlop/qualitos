package com.openlab.qualitos.quality.pdca.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Pièce jointe apportée en preuve à une étape (ADR 0061). Seules ses métadonnées
 * sont ici ; le binaire vit dans le stockage objet, sous {@code objectKey}.
 * Immuable : une pièce se retire et se reverse, elle ne se déplace pas.
 */
public record PdcaStepEvidence(
        UUID id,
        UUID tenantId,
        UUID cycleId,
        UUID stepId,
        String objectKey,
        String contentType,
        long sizeBytes,
        String originalFilename,
        UUID uploadedBy,
        Instant createdAt
) {}
