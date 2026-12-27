package com.openlab.qualitos.quality.pdca.application;

import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidence;

import java.util.UUID;

/** Consigne au journal chaîné du client le dépôt et le retrait d'une preuve (§11.5). */
public interface EvidenceAuditPort {

    void record(UUID actor, String action, PdcaStepEvidence evidence, String summary);
}
