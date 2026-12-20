package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Le port de persistance des analyses de preuves, réalisé dans {@code infrastructure/}. */
public interface EvidenceAnalysisRepository {

    EvidenceAnalysis save(EvidenceAnalysis analysis);

    Optional<EvidenceAnalysis> findById(UUID tenantId, UUID id);

    /** L'analyse en cours de cette preuve, s'il y en a une : il n'y en a jamais deux. */
    Optional<EvidenceAnalysis> findRunning(UUID tenantId, UUID evidenceId);

    /** Les analyses en cours des preuves de cette adoption, la plus récente d'abord. */
    List<EvidenceAnalysis> findRunningByAdoption(UUID tenantId, UUID adoptionId);
}
