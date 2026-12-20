package com.openlab.qualitos.quality.standards.evidenceupload.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Le dépôt d'une preuve, en JUnit nu. */
class EvidenceDepositTest {

    static final Instant NOW = Instant.parse("2026-12-20T09:15:42Z");
    static final UUID SALT = UUID.fromString("a1b2c3d4-0000-0000-0000-000000000000");
    static final byte[] BYTES = {1, 2, 3};

    @Test
    void le_code_est_date_et_distingue_et_le_titre_vient_du_nom_du_fichier() {
        EvidenceDeposit d = EvidenceDeposit.of("Politique  qualité\tv3.pdf", "application/pdf", BYTES, NOW, SALT);
        assertThat(d.code()).isEqualTo("PRV-20261220-091542-A1B2C3");
        assertThat(d.title()).isEqualTo("Politique qualité v3");
        assertThat(d.fileName()).isEqualTo("Politique  qualité\tv3.pdf");
        assertThat(d.contentType()).isEqualTo("application/pdf");
        assertThat(d.content()).isSameAs(BYTES);
        assertThat(d.isImage()).isFalse();
    }

    @Test
    void le_chemin_joint_par_un_navigateur_ancien_est_retire() {
        assertThat(EvidenceDeposit.of("C:\\Users\\x\\rapport.docx", null, BYTES, NOW, SALT).fileName())
                .isEqualTo("rapport.docx");
        assertThat(EvidenceDeposit.of("/tmp/a/rapport.docx", null, BYTES, NOW, SALT).fileName())
                .isEqualTo("rapport.docx");
    }

    @Test
    void un_nom_sans_extension_reste_entier_et_un_long_nom_est_borne() {
        assertThat(EvidenceDeposit.of(".pdf", null, BYTES, NOW, SALT).title()).isEqualTo(".pdf");
        assertThat(EvidenceDeposit.of("sans-extension", null, BYTES, NOW, SALT).title()).isEqualTo("sans-extension");
        String longName = "a".repeat(300) + ".pdf";
        assertThat(EvidenceDeposit.of(longName, null, BYTES, NOW, SALT).title()).hasSize(EvidenceDeposit.MAX_TITLE);
    }

    @Test
    void une_image_se_reconnait_a_son_type_ou_a_son_extension() {
        assertThat(EvidenceDeposit.of("photo", "image/png", BYTES, NOW, SALT).isImage()).isTrue();
        assertThat(EvidenceDeposit.of("photo.JPG", "application/octet-stream", BYTES, NOW, SALT).isImage()).isTrue();
        assertThat(EvidenceDeposit.of("scan.heic", null, BYTES, NOW, SALT).isImage()).isTrue();
        assertThat(EvidenceDeposit.of("note.txt", "text/plain", BYTES, NOW, SALT).isImage()).isFalse();
        assertThat(EvidenceDeposit.of("note", null, BYTES, NOW, SALT).isImage()).isFalse();
    }

    @Test
    void un_fichier_vide_ou_sans_nom_est_refuse() {
        assertThatThrownBy(() -> EvidenceDeposit.of("a.pdf", null, new byte[0], NOW, SALT))
                .isInstanceOf(EvidenceFileRejectedException.class);
        assertThatThrownBy(() -> EvidenceDeposit.of("a.pdf", null, null, NOW, SALT))
                .isInstanceOf(EvidenceFileRejectedException.class);
        assertThatThrownBy(() -> EvidenceDeposit.of(" ", null, BYTES, NOW, SALT))
                .isInstanceOf(EvidenceFileRejectedException.class);
        assertThatThrownBy(() -> EvidenceDeposit.of(null, null, BYTES, NOW, SALT))
                .isInstanceOf(EvidenceFileRejectedException.class);
        assertThatThrownBy(() -> EvidenceDeposit.of("dossier/", null, BYTES, NOW, SALT))
                .isInstanceOf(EvidenceFileRejectedException.class);
    }

    @Test
    void un_depot_est_date_et_distingue() {
        assertThatThrownBy(() -> EvidenceDeposit.of("a.pdf", null, BYTES, null, SALT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceDeposit.of("a.pdf", null, BYTES, NOW, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
