package com.openlab.qualitos.quality.nonconformity.photoanalysis.application;

import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts.Executor.Admission;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts.ExternalProviderException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts.ModelWithoutImagesException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts.UnusableAnswerException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysis;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysisFailure;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysisRepository;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoNotFoundException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoNotReadableException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoReading;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * L'analyse des défauts visibles sur une photo déjà jointe à un écart (ADR 0176).
 *
 * <p>Le modèle local met 40 à 130 s par photo (mesure du 24 décembre 2026) quand
 * l'ingress coupe à 60 s : la demande rend tout de suite l'analyse, que l'écran relit.
 *
 * <p>Classe simple, sans annotation de cadre (CLAUDE.md §18.3).
 */
public class PhotoAnalysisService {

    private final PhotoAnalysisRepository analyses;
    private final PhotoAnalysisPorts.NcPhotos photos;
    private final PhotoAnalysisPorts.DefectReader reader;
    private final PhotoAnalysisPorts.Executor executor;
    private final PhotoAnalysisPorts.TenantProvider tenants;
    private final PhotoAnalysisPorts.ActorProvider actors;
    private final Clock clock;

    @SuppressWarnings("java:S107") // un port par dépendance : c'est ce qui rend le cas d'usage testable
    public PhotoAnalysisService(PhotoAnalysisRepository analyses, PhotoAnalysisPorts.NcPhotos photos,
                                PhotoAnalysisPorts.DefectReader reader, PhotoAnalysisPorts.Executor executor,
                                PhotoAnalysisPorts.TenantProvider tenants, PhotoAnalysisPorts.ActorProvider actors,
                                Clock clock) {
        this.analyses = Objects.requireNonNull(analyses);
        this.photos = Objects.requireNonNull(photos);
        this.reader = Objects.requireNonNull(reader);
        this.executor = Objects.requireNonNull(executor);
        this.tenants = Objects.requireNonNull(tenants);
        this.actors = Objects.requireNonNull(actors);
        this.clock = Objects.requireNonNull(clock);
    }

    /** Lance l'analyse et rend la main ; si elle tourne déjà pour cette photo, rend celle qui tourne. */
    public PhotoAnalysisView start(UUID ncId, UUID photoId) {
        UUID tenantId = tenants.requireTenantId();
        UUID actor = actors.requireActorId();
        if (!photos.find(tenantId, ncId, photoId).orElseThrow(() -> new PhotoNotFoundException(photoId))
                .isReadable()) {
            throw new PhotoNotReadableException();
        }
        Instant now = clock.instant();
        Optional<PhotoAnalysis> running = analyses.findRunning(tenantId, photoId);
        if (running.isPresent()) {
            PhotoAnalysis current = running.get();
            if (!current.expireIfOverdue(now)) {
                return PhotoAnalysisView.of(current);
            }
            analyses.save(current);
        }
        PhotoAnalysis analysis = analyses.save(
                PhotoAnalysis.start(UUID.randomUUID(), tenantId, ncId, photoId, actor, now));
        UUID id = analysis.getId();
        Admission admitted = executor.submit(tenantId, id, () -> run(tenantId, id));
        if (admitted == Admission.ACCEPTED) {
            return PhotoAnalysisView.of(analysis);
        }
        analysis.fail(admitted == Admission.TENANT_BUSY
                ? PhotoAnalysisFailure.TENANT_BUSY : PhotoAnalysisFailure.SATURATED, clock.instant());
        return PhotoAnalysisView.of(analyses.save(analysis));
    }

    /**
     * Le travail du fil de fond. L'analyse est relue avant d'être close : expirée ou
     * effacée avec sa photo entre-temps, elle n'est pas réécrite.
     */
    void run(UUID tenantId, UUID id) {
        Optional<PhotoAnalysis> found = analyses.findById(tenantId, id).filter(PhotoAnalysis::isRunning);
        if (found.isEmpty()) {
            return;
        }
        PhotoReading reading = null;
        PhotoAnalysisFailure failure = null;
        try {
            reading = reader.read(photos.read(tenantId, found.get().getNcId(), found.get().getPhotoId()));
        } catch (ExternalProviderException refused) {
            failure = PhotoAnalysisFailure.EXTERNAL_PROVIDER;
        } catch (ModelWithoutImagesException blind) {
            failure = PhotoAnalysisFailure.MODEL_WITHOUT_IMAGES;
        } catch (UnusableAnswerException unusable) {
            failure = PhotoAnalysisFailure.UNUSABLE_ANSWER;
        } catch (RuntimeException failed) {
            // Passerelle en panne, photo retirée, stockage coupé : l'écran propose de relancer.
            failure = PhotoAnalysisFailure.ERROR;
        }
        Optional<PhotoAnalysis> current = analyses.findById(tenantId, id).filter(PhotoAnalysis::isRunning);
        if (current.isEmpty()) {
            return;
        }
        PhotoAnalysis analysis = current.get();
        if (failure == null) {
            analysis.complete(reading, clock.instant());
        } else {
            analysis.fail(failure, clock.instant());
        }
        analyses.save(analysis);
    }

    /** La dernière analyse de chaque photo de l'écart ; une orpheline se lit expirée. */
    public List<PhotoAnalysisView> latest(UUID ncId) {
        UUID tenantId = tenants.requireTenantId();
        if (!photos.isVisible(tenantId, ncId)) {
            throw new PhotoNotFoundException(ncId);
        }
        Instant now = clock.instant();
        Set<UUID> seen = new HashSet<>();
        return analyses.findByNc(tenantId, ncId).stream()
                .filter(a -> seen.add(a.getPhotoId()))
                .map(a -> a.expireIfOverdue(now) ? analyses.save(a) : a)
                .map(PhotoAnalysisView::of)
                .toList();
    }
}
