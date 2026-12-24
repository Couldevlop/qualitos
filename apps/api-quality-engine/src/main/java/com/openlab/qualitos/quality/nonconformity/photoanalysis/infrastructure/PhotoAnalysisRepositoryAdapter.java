package com.openlab.qualitos.quality.nonconformity.photoanalysis.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysis;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysisFailure;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysisRepository;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysisStatus;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoDefect;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoReading;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptateur JPA du port {@link PhotoAnalysisRepository}. L'analyse attend l'IA sans
 * tenir de transaction : chaque écriture est validée avant que le fil de fond ne relise.
 */
@Component
public class PhotoAnalysisRepositoryAdapter implements PhotoAnalysisRepository {

    private final PhotoAnalysisJpaRepository jpa;
    private final ObjectMapper json;

    public PhotoAnalysisRepositoryAdapter(PhotoAnalysisJpaRepository jpa, ObjectMapper json) {
        this.jpa = jpa;
        this.json = json;
    }

    @Override
    public PhotoAnalysis save(PhotoAnalysis a) {
        PhotoAnalysisJpaEntity e = jpa.findById(a.getId()).orElseGet(PhotoAnalysisJpaEntity::new);
        if (e.getTenantId() != null && !e.getTenantId().equals(a.getTenantId())) {
            throw new IllegalStateException("Écriture refusée : l'analyse appartient à un autre client");
        }
        e.setId(a.getId());
        e.setTenantId(a.getTenantId());
        e.setNcId(a.getNcId());
        e.setPhotoId(a.getPhotoId());
        e.setRequestedBy(a.getRequestedBy());
        e.setStatus(a.getStatus().name());
        e.setSubject(a.getReading() == null ? null : a.getReading().subject());
        e.setDefects(a.getReading() == null ? null : write(a.getReading().defects()));
        e.setFailure(a.getFailure() == null ? null : a.getFailure().name());
        e.setStartedAt(a.getStartedAt());
        e.setFinishedAt(a.getFinishedAt());
        return toDomain(jpa.saveAndFlush(e));
    }

    @Override
    public Optional<PhotoAnalysis> findById(UUID tenantId, UUID id) {
        return jpa.findByIdAndTenantId(id, tenantId).map(this::toDomain);
    }

    @Override
    public Optional<PhotoAnalysis> findRunning(UUID tenantId, UUID photoId) {
        return jpa.findFirstByTenantIdAndPhotoIdAndStatus(tenantId, photoId, PhotoAnalysisStatus.RUNNING.name())
                .map(this::toDomain);
    }

    @Override
    public List<PhotoAnalysis> findByNc(UUID tenantId, UUID ncId) {
        return jpa.findByTenantIdAndNcIdOrderByStartedAtDesc(tenantId, ncId).stream().map(this::toDomain).toList();
    }

    private PhotoAnalysis toDomain(PhotoAnalysisJpaEntity e) {
        return PhotoAnalysis.rehydrate(e.getId(), e.getTenantId(), e.getNcId(), e.getPhotoId(), e.getRequestedBy(),
                e.getStartedAt(), PhotoAnalysisStatus.valueOf(e.getStatus()),
                e.getSubject() == null ? null : new PhotoReading(e.getSubject(), read(e.getDefects())),
                e.getFailure() == null ? null : PhotoAnalysisFailure.valueOf(e.getFailure()), e.getFinishedAt());
    }

    private String write(List<PhotoDefect> defects) {
        try {
            return json.writeValueAsString(defects);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Défauts non sérialisables", e);
        }
    }

    private List<PhotoDefect> read(String defects) {
        try {
            return json.readValue(defects, new TypeReference<>() { });
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Défauts enregistrés illisibles", e);
        }
    }
}
