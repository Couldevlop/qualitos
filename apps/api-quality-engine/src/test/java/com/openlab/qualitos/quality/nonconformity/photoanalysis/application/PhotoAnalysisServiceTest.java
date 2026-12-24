package com.openlab.qualitos.quality.nonconformity.photoanalysis.application;

import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts.Executor.Admission;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts.ExternalProviderException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts.ModelWithoutImagesException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts.UnusableAnswerException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysis;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysisFailure;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysisRepository;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysisStatus;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoDefect;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoNotFoundException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoNotReadableException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoReading;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoRef;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Lancer, mener et relire l'analyse d'une photo déjà jointe. */
class PhotoAnalysisServiceTest {

    static final Instant NOW = Instant.parse("2026-12-24T09:00:00Z");
    static final UUID TENANT = UUID.randomUUID();
    static final UUID ACTOR = UUID.randomUUID();
    static final UUID NC = UUID.randomUUID();
    static final UUID PHOTO = UUID.randomUUID();
    static final byte[] BYTES = {1, 2, 3};
    static final PhotoReading READING =
            new PhotoReading("Une bielle", List.of(new PhotoDefect("Fissure", "bord", "Ligne sombre", 70)));

    static final class Registry implements PhotoAnalysisRepository {
        final Map<UUID, PhotoAnalysis> rows = new LinkedHashMap<>();

        @Override public PhotoAnalysis save(PhotoAnalysis a) { rows.put(a.getId(), a); return a; }
        @Override public Optional<PhotoAnalysis> findById(UUID t, UUID id) { return Optional.ofNullable(rows.get(id)); }
        @Override public Optional<PhotoAnalysis> findRunning(UUID t, UUID photo) {
            return rows.values().stream().filter(a -> a.isRunning() && a.getPhotoId().equals(photo)).findFirst();
        }
        @Override public List<PhotoAnalysis> findByNc(UUID t, UUID nc) {
            return rows.values().stream().sorted(Comparator.comparing(PhotoAnalysis::getStartedAt).reversed()).toList();
        }
    }

    final Registry registry = new Registry();
    final PhotoAnalysisPorts.NcPhotos photos = mock(PhotoAnalysisPorts.NcPhotos.class);
    final PhotoAnalysisPorts.DefectReader reader = mock(PhotoAnalysisPorts.DefectReader.class);
    Admission admission = Admission.ACCEPTED;
    Runnable held;
    final PhotoAnalysisService service = new PhotoAnalysisService(registry, photos, reader,
            (tenant, id, work) -> {
                held = work;
                return admission;
            }, () -> TENANT, () -> ACTOR, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void setUp() {
        when(photos.isVisible(TENANT, NC)).thenReturn(true);
        when(photos.find(TENANT, NC, PHOTO)).thenReturn(Optional.of(new PhotoRef(PHOTO, "image/jpeg")));
        when(photos.read(TENANT, NC, PHOTO)).thenReturn(BYTES);
    }

    static PhotoAnalysis startedAt(Instant at) {
        return PhotoAnalysis.start(UUID.randomUUID(), TENANT, NC, PHOTO, ACTOR, at);
    }

    @Test
    void la_demande_rend_la_main_puis_la_lecture_se_retrouve() {
        PhotoAnalysisView started = service.start(NC, PHOTO);
        assertThat(started.status()).isEqualTo(PhotoAnalysisStatus.RUNNING);
        assertThat(started.defects()).isEmpty();
        assertThat(started.subject()).isNull();
        verifyNoInteractions(reader);
        assertThat(registry.rows.get(started.id()).getRequestedBy()).isEqualTo(ACTOR);

        when(reader.read(BYTES)).thenReturn(READING);
        held.run();

        PhotoAnalysisView done = service.latest(NC).get(0);
        assertThat(done.id()).isEqualTo(started.id());
        assertThat(done.status()).isEqualTo(PhotoAnalysisStatus.DONE);
        assertThat(done.subject()).isEqualTo("Une bielle");
        assertThat(done.defects()).isEqualTo(READING.defects());
        assertThat(done.finishedAt()).isEqualTo(NOW);
    }

    @Test
    void une_photo_introuvable_ou_un_document_ne_lance_rien() {
        when(photos.find(TENANT, NC, PHOTO)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.start(NC, PHOTO)).isInstanceOf(PhotoNotFoundException.class);
        when(photos.find(TENANT, NC, PHOTO)).thenReturn(Optional.of(new PhotoRef(PHOTO, "application/pdf")));
        assertThatThrownBy(() -> service.start(NC, PHOTO)).isInstanceOf(PhotoNotReadableException.class);
        assertThat(registry.rows).isEmpty();
        assertThat(held).isNull();
    }

    @Test
    void une_analyse_deja_en_cours_est_rendue_telle_quelle() {
        UUID first = service.start(NC, PHOTO).id();
        held = null;
        assertThat(service.start(NC, PHOTO).id()).isEqualTo(first);
        assertThat(held).isNull();
    }

    @Test
    void une_orpheline_laisse_la_place_a_une_nouvelle() {
        PhotoAnalysis orphan = registry.save(startedAt(NOW.minusSeconds(3600)));
        assertThat(service.start(NC, PHOTO).id()).isNotEqualTo(orphan.getId());
        assertThat(orphan.getFailure()).isEqualTo(PhotoAnalysisFailure.EXPIRED);
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> refusals() {
        return Stream.of(arguments(Admission.FULL, PhotoAnalysisFailure.SATURATED),
                arguments(Admission.TENANT_BUSY, PhotoAnalysisFailure.TENANT_BUSY));
    }

    @ParameterizedTest
    @MethodSource("refusals")
    void un_fil_plein_se_dit_tout_de_suite(Admission refused, PhotoAnalysisFailure expected) {
        admission = refused;
        PhotoAnalysisView view = service.start(NC, PHOTO);
        assertThat(view.status()).isEqualTo(PhotoAnalysisStatus.FAILED);
        assertThat(view.failure()).isEqualTo(expected);
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> failures() {
        return Stream.of(
                arguments(new ExternalProviderException(null), PhotoAnalysisFailure.EXTERNAL_PROVIDER),
                arguments(new ModelWithoutImagesException(null), PhotoAnalysisFailure.MODEL_WITHOUT_IMAGES),
                arguments(new UnusableAnswerException("x"), PhotoAnalysisFailure.UNUSABLE_ANSWER),
                arguments(new IllegalStateException("panne"), PhotoAnalysisFailure.ERROR));
    }

    @ParameterizedTest
    @MethodSource("failures")
    void un_echec_garde_sa_raison(RuntimeException thrown, PhotoAnalysisFailure expected) {
        when(reader.read(any())).thenThrow(thrown);
        service.start(NC, PHOTO);
        held.run();
        assertThat(service.latest(NC).get(0).failure()).isEqualTo(expected);
    }

    @Test
    void une_analyse_effacee_ou_expiree_entre_temps_n_est_pas_reecrite() {
        UUID id = service.start(NC, PHOTO).id();
        when(reader.read(BYTES)).thenAnswer(call -> {
            registry.rows.clear(); // la photo a été supprimée pendant la lecture
            return READING;
        });
        held.run();
        assertThat(registry.rows).isEmpty();

        service.run(TENANT, id);
        verify(reader).read(BYTES);
    }

    @Test
    void la_liste_garde_la_derniere_analyse_de_chaque_photo_et_expire_les_orphelines() {
        PhotoAnalysis old = startedAt(NOW.minusSeconds(7200));
        old.fail(PhotoAnalysisFailure.ERROR, NOW.minusSeconds(7100));
        registry.save(old);
        PhotoAnalysis orphan = registry.save(startedAt(NOW.minusSeconds(3600)));

        List<PhotoAnalysisView> latest = service.latest(NC);

        assertThat(latest).extracting(PhotoAnalysisView::id).containsExactly(orphan.getId());
        assertThat(latest.get(0).failure()).isEqualTo(PhotoAnalysisFailure.EXPIRED);
    }

    @Test
    void un_ecart_hors_de_portee_n_existe_pas() {
        when(photos.isVisible(TENANT, NC)).thenReturn(false);
        assertThatThrownBy(() -> service.latest(NC)).isInstanceOf(PhotoNotFoundException.class);
        verify(photos, never()).read(any(), any(), any());
    }
}
