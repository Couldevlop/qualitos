package com.openlab.qualitos.quality.pdca.domain;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Ce qu'on accepte comme pièce : le contenu décide, pas l'étiquette. */
class EvidenceFileTest {

    private static final byte[] PDF = "%PDF-1.7 contenu".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] ZIP = {0x50, 0x4B, 0x03, 0x04, 1, 2, 3};
    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Test
    void normalise_le_type_et_tire_l_extension_du_type_valide() {
        EvidenceFile f = EvidenceFile.accept("  APPLICATION/PDF  ", "x.exe", PDF);

        assertThat(f.contentType()).isEqualTo("application/pdf");
        assertThat(f.extension()).isEqualTo("pdf");
        assertThat(EvidenceFile.accept(DOCX, "p.docx", ZIP).extension()).isEqualTo("docx");
        assertThat(EvidenceFile.accept(XLSX, "r.xlsx", ZIP).extension()).isEqualTo("xlsx");
    }

    @Test
    void neutralise_le_nom_d_origine() {
        assertThat(EvidenceFile.accept("application/pdf", "C:\\dossier\\relevé final.pdf", PDF).originalFilename())
                .isEqualTo("relev__final.pdf");
        assertThat(EvidenceFile.accept("application/pdf", "../../etc/passwd", PDF).originalFilename())
                .isEqualTo("passwd");
        assertThat(EvidenceFile.accept("application/pdf", "a".repeat(400) + ".pdf", PDF).originalFilename())
                .hasSize(255);
        assertThat(EvidenceFile.accept("application/pdf", null, PDF).originalFilename()).isNull();
        assertThat(EvidenceFile.accept("application/pdf", "   ", PDF).originalFilename()).isNull();
    }

    @Test
    void refuse_un_fichier_vide() {
        assertThatThrownBy(() -> EvidenceFile.accept("application/pdf", "x.pdf", new byte[0]))
                .isInstanceOf(PdcaStepEvidenceValidationException.class);
        assertThatThrownBy(() -> EvidenceFile.accept("application/pdf", "x.pdf", null))
                .isInstanceOf(PdcaStepEvidenceValidationException.class);
    }

    @Test
    void refuse_au_dela_de_dix_mega_octets() {
        byte[] tooBig = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy(PDF, 0, tooBig, 0, PDF.length);

        assertThatThrownBy(() -> EvidenceFile.accept("application/pdf", "gros.pdf", tooBig))
                .isInstanceOf(PdcaStepEvidenceTooLargeException.class);
    }

    @Test
    void refuse_un_type_absent_ou_hors_liste() {
        assertThatThrownBy(() -> EvidenceFile.accept("application/x-msdownload", "x.exe", PDF))
                .isInstanceOf(PdcaStepEvidenceValidationException.class)
                .hasMessageContaining("Unsupported content type");
        assertThatThrownBy(() -> EvidenceFile.accept(null, "x.pdf", PDF))
                .isInstanceOf(PdcaStepEvidenceValidationException.class);
    }

    @Test
    void refuse_un_executable_renomme_en_pdf() {
        assertThatThrownBy(() -> EvidenceFile.accept("application/pdf", "faux.pdf", new byte[]{'M', 'Z', 0, 1, 2}))
                .isInstanceOf(PdcaStepEvidenceValidationException.class)
                .hasMessageContaining("does not match the declared type");
    }

    @Test
    void reconnait_les_signatures_de_chaque_type_admis() {
        assertThat(EvidenceFile.magicBytesMatch("application/pdf", PDF)).isTrue();
        assertThat(EvidenceFile.magicBytesMatch(DOCX, ZIP)).isTrue();
        assertThat(EvidenceFile.magicBytesMatch(XLSX, ZIP)).isTrue();
        assertThat(EvidenceFile.magicBytesMatch("image/jpeg",
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00})).isTrue();
        assertThat(EvidenceFile.magicBytesMatch("image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A})).isTrue();
        assertThat(EvidenceFile.magicBytesMatch("image/webp",
                new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'})).isTrue();
        assertThat(EvidenceFile.magicBytesMatch("image/heic",
                new byte[]{0, 0, 0, 0x18, 'f', 't', 'y', 'p'})).isTrue();
    }

    @Test
    void rejette_les_signatures_incoherentes_et_les_contenus_trop_courts() {
        assertThat(EvidenceFile.magicBytesMatch("application/pdf", new byte[]{0x25})).isFalse();
        assertThat(EvidenceFile.magicBytesMatch(DOCX, PDF)).isFalse();
        assertThat(EvidenceFile.magicBytesMatch("image/jpeg", new byte[]{0x00, 0x01, 0x02})).isFalse();
        assertThat(EvidenceFile.magicBytesMatch("image/png", new byte[]{(byte) 0x89, 0x50})).isFalse();
        assertThat(EvidenceFile.magicBytesMatch("image/webp", new byte[]{'R', 'I', 'F', 'F'})).isFalse();
        assertThat(EvidenceFile.magicBytesMatch("image/webp", new byte[12])).isFalse();
        assertThat(EvidenceFile.magicBytesMatch("image/heic", new byte[]{0, 0, 0})).isFalse();
        assertThat(EvidenceFile.magicBytesMatch("text/plain", PDF)).isFalse();
    }

    /** WAV et AVI ouvrent sur RIFF, MP4 et MOV sur une boîte ISO : chaque lettre du marqueur compte. */
    @Test
    void rejette_les_formats_cousins() {
        for (String mark : List.of("XEBP", "WXBP", "WEXP", "WEBX")) {
            byte[] c = ("RIFF0000" + mark).getBytes(StandardCharsets.US_ASCII);
            assertThat(EvidenceFile.magicBytesMatch("image/webp", c)).describedAs(mark).isFalse();
        }
        for (String box : List.of("Xtyp", "fXyp", "ftXp", "ftyX")) {
            byte[] c = ("0000" + box).getBytes(StandardCharsets.US_ASCII);
            assertThat(EvidenceFile.magicBytesMatch("image/heic", c)).describedAs(box).isFalse();
        }
    }

    @Test
    void les_plafonds_se_refusent_a_la_borne_exacte() {
        long max = 25L * 1024 * 1024;
        assertThatCode(() -> EvidenceQuota.requireRoomOnStep(0)).doesNotThrowAnyException();
        assertThatThrownBy(() -> EvidenceQuota.requireRoomOnStep(EvidenceQuota.MAX_PER_STEP))
                .isInstanceOf(PdcaStateException.class);
        assertThatCode(() -> EvidenceQuota.requireRoomOnCycle(max - 10, 10)).doesNotThrowAnyException();
        assertThatThrownBy(() -> EvidenceQuota.requireRoomOnCycle(max - 10, 11))
                .isInstanceOf(PdcaStateException.class).hasMessageContaining("25 MB");
    }
}
