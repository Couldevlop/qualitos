package com.openlab.qualitos.quality.nonconformity.photoanalysis.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/** L'analyse d'une photo : un seul dénouement, et ce qu'elle porte répond à son état. */
class PhotoAnalysisTest {

    static final Instant NOW = Instant.parse("2026-12-24T09:00:00Z");
    static final PhotoDefect CRACK = new PhotoDefect("Fissure", "bord gauche", "Ligne sombre", 70);
    static final PhotoReading READING = new PhotoReading("Une bielle", List.of(CRACK));

    static PhotoAnalysis running() {
        return PhotoAnalysis.start(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), NOW);
    }

    @Test
    void aboutie_elle_porte_sa_lecture_et_ne_se_termine_plus() {
        PhotoAnalysis a = running();
        assertThat(a.isRunning()).isTrue();

        a.complete(READING, NOW.plusSeconds(90));

        assertThat(a.getStatus()).isEqualTo(PhotoAnalysisStatus.DONE);
        assertThat(a.getReading()).isEqualTo(READING);
        assertThat(a.getFinishedAt()).isEqualTo(NOW.plusSeconds(90));
        assertThat(a.getFailure()).isNull();
        assertThatIllegalStateException().isThrownBy(() -> a.fail(PhotoAnalysisFailure.ERROR, NOW));
        assertThatIllegalStateException().isThrownBy(() -> a.complete(READING, NOW));
        assertThat(a.expireIfOverdue(NOW.plusSeconds(99999))).isFalse();
    }

    @Test
    void en_echec_elle_dit_pourquoi() {
        PhotoAnalysis a = running();
        assertThatIllegalArgumentException().isThrownBy(() -> a.fail(null, NOW));
        assertThatIllegalArgumentException().isThrownBy(() -> a.fail(PhotoAnalysisFailure.ERROR, null));
        a.fail(PhotoAnalysisFailure.ERROR, NOW);
        assertThat(a.getStatus()).isEqualTo(PhotoAnalysisStatus.FAILED);
        assertThat(a.getFailure()).isEqualTo(PhotoAnalysisFailure.ERROR);
    }

    @Test
    void elle_n_expire_que_passe_son_echeance() {
        PhotoAnalysis a = running();
        Instant deadline = NOW.plus(PhotoAnalysis.DEADLINE);
        assertThat(a.expireIfOverdue(deadline)).isFalse();
        assertThat(a.expireIfOverdue(deadline.plusMillis(1))).isTrue();
        assertThat(a.getFailure()).isEqualTo(PhotoAnalysisFailure.EXPIRED);
    }

    @Test
    void une_analyse_incomplete_ou_incoherente_n_existe_pas() {
        UUID id = UUID.randomUUID();
        assertThatIllegalArgumentException().isThrownBy(() -> PhotoAnalysis.start(null, id, id, id, id, NOW));
        assertThatIllegalArgumentException().isThrownBy(() -> PhotoAnalysis.start(id, null, id, id, id, NOW));
        assertThatIllegalArgumentException().isThrownBy(() -> PhotoAnalysis.start(id, id, null, id, id, NOW));
        assertThatIllegalArgumentException().isThrownBy(() -> PhotoAnalysis.start(id, id, id, null, id, NOW));
        assertThatIllegalArgumentException().isThrownBy(() -> PhotoAnalysis.start(id, id, id, id, null, NOW));
        assertThatIllegalArgumentException().isThrownBy(() -> PhotoAnalysis.start(id, id, id, id, id, null));
        assertThatIllegalArgumentException().isThrownBy(() -> PhotoAnalysis.rehydrate(id, id, id, id, id, NOW,
                null, null, null, null));
        assertThatIllegalArgumentException().isThrownBy(() -> PhotoAnalysis.rehydrate(id, id, id, id, id, NOW,
                PhotoAnalysisStatus.DONE, null, null, NOW));
        assertThatIllegalArgumentException().isThrownBy(() -> PhotoAnalysis.rehydrate(id, id, id, id, id, NOW,
                PhotoAnalysisStatus.FAILED, null, null, NOW));
        assertThatIllegalArgumentException().isThrownBy(() -> PhotoAnalysis.rehydrate(id, id, id, id, id, NOW,
                PhotoAnalysisStatus.RUNNING, null, null, NOW));
        PhotoAnalysis a = running();
        assertThatIllegalArgumentException().isThrownBy(() -> a.complete(null, NOW));
        assertThatIllegalArgumentException().isThrownBy(() -> a.complete(READING, null));
    }

    @Test
    void un_defaut_a_un_nom_une_description_et_une_confiance_bornee() {
        assertThatIllegalArgumentException().isThrownBy(() -> new PhotoDefect(null, "", "x", 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new PhotoDefect(" ", "", "x", 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new PhotoDefect("x", "", null, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new PhotoDefect("x", "", " ", 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new PhotoDefect("x", "", "x", -1));
        assertThatIllegalArgumentException().isThrownBy(() -> new PhotoDefect("x", "", "x", 101));
    }

    @Test
    void une_lecture_dit_ce_que_montre_la_photo_et_cinq_defauts_au_plus() {
        assertThat(new PhotoReading("Une pièce saine", List.of()).defects()).isEmpty();
        assertThatIllegalArgumentException().isThrownBy(() -> new PhotoReading(null, List.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> new PhotoReading(" ", List.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> new PhotoReading("x", null));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PhotoReading("x", Collections.nCopies(6, CRACK)));
    }

    @ParameterizedTest
    @CsvSource(value = {"image/jpeg,true", "image/png,true", "image/heic,false", "image/webp,false",
            "application/pdf,false", "NULL,false"}, nullValues = "NULL")
    void seules_les_photos_jpeg_et_png_se_lisent(String type, boolean readable) {
        assertThat(new PhotoRef(UUID.randomUUID(), type).isReadable()).isEqualTo(readable);
        assertThatIllegalArgumentException().isThrownBy(() -> new PhotoRef(null, type));
    }
}
