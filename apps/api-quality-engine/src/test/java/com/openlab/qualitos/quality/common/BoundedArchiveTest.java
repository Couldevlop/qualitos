package com.openlab.qualitos.quality.common;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Les bornes de volume et de nombre sont éprouvées avec le lecteur de documents ; ici, l'encodage. */
class BoundedArchiveTest {

    private static byte[] archive(byte[] entry) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("a.xml"));
            zip.write(entry);
            zip.closeEntry();
        }
        return out.toByteArray();
    }

    private static void refused(byte[] entry) throws IOException {
        byte[] archive = archive(entry);
        assertThatThrownBy(() -> BoundedArchive.require(archive, 1_000_000)).isInstanceOf(IOException.class);
    }

    @Test
    void un_encodage_ou_les_balises_ne_se_comptent_pas_est_refuse() throws Exception {
        refused("<?xml version=\"1.0\" encoding=\"Cp037\"?><a/>".getBytes(Charset.forName("Cp037")));
        refused("<?xml version=\"1.0\" encoding=\"Cp037\"?>".getBytes(StandardCharsets.US_ASCII));
        refused("<?xml version='1.0' encoding = 'UTF-7'?><a/>".getBytes(StandardCharsets.US_ASCII));
        refused(("<?xml " + " ".repeat(2_000) + "encoding='Cp037'?>").getBytes(StandardCharsets.US_ASCII));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?><a/>", "<?xml version='1.0'?><a/>", "<a/>", "x", "image"})
    void un_contenu_ordinaire_passe(String entry) throws Exception {
        byte[] plain = archive(entry.getBytes(StandardCharsets.UTF_8));
        byte[] marked = archive(("\uFEFF" + entry).getBytes(StandardCharsets.UTF_8));
        assertThatCode(() -> BoundedArchive.require(plain, 1_000_000)).doesNotThrowAnyException();
        assertThatCode(() -> BoundedArchive.require(marked, 1_000_000)).doesNotThrowAnyException();
    }

    @Test
    void l_utf_16_se_compte_et_passe() throws Exception {
        byte[] utf16 = archive("<?xml version=\"1.0\" encoding=\"UTF-16\"?><a/>".getBytes(StandardCharsets.UTF_16));
        assertThatCode(() -> BoundedArchive.require(utf16, 1_000_000)).doesNotThrowAnyException();
    }
}
