package com.openlab.qualitos.quality.nonconformity.photoanalysis.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Le registre des analyses de photos, toujours lu pour un client. */
public interface PhotoAnalysisRepository {

    PhotoAnalysis save(PhotoAnalysis analysis);

    Optional<PhotoAnalysis> findById(UUID tenantId, UUID id);

    Optional<PhotoAnalysis> findRunning(UUID tenantId, UUID photoId);

    /** Les analyses des photos d'un écart, la plus récente d'abord. */
    List<PhotoAnalysis> findByNc(UUID tenantId, UUID ncId);
}
