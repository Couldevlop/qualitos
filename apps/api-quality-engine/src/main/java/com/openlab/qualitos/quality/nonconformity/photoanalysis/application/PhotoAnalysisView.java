package com.openlab.qualitos.quality.nonconformity.photoanalysis.application;

import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysis;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysisFailure;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysisStatus;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoDefect;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** L'analyse d'une photo, telle que l'écran la lit. */
public record PhotoAnalysisView(UUID id, UUID photoId, PhotoAnalysisStatus status, String subject,
                                List<PhotoDefect> defects, PhotoAnalysisFailure failure, Instant startedAt,
                                Instant finishedAt) {

    static PhotoAnalysisView of(PhotoAnalysis a) {
        return new PhotoAnalysisView(a.getId(), a.getPhotoId(), a.getStatus(),
                a.getReading() == null ? null : a.getReading().subject(),
                a.getReading() == null ? List.of() : a.getReading().defects(),
                a.getFailure(), a.getStartedAt(), a.getFinishedAt());
    }
}
