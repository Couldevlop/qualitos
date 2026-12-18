package com.openlab.qualitos.quality.procedure.infrastructure.grounding;

import com.openlab.qualitos.quality.docs.DocumentBlob;
import com.openlab.qualitos.quality.docs.DocumentVersion;
import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GedTextExtractorTest {

    @SuppressWarnings("unchecked")
    private final ObjectProvider<ObjectStorage> provider = mock(ObjectProvider.class);
    private final ObjectStorage storage = mock(ObjectStorage.class);
    private final GedTextExtractor extractor = new GedTextExtractor(provider);

    private static DocumentVersion version(String content, String type) {
        DocumentVersion v = mock(DocumentVersion.class);
        when(v.getContent()).thenReturn(content);
        if (type != null) {
            DocumentBlob blob = mock(DocumentBlob.class);
            when(blob.getObjectKey()).thenReturn("tenant/blob");
            when(blob.getContentType()).thenReturn(type);
            when(v.getBlob()).thenReturn(blob);
        }
        return v;
    }

    private void stored(byte[] bytes, String encoding) {
        when(provider.getIfAvailable()).thenReturn(storage);
        doReturn(new ObjectStorage.StoredContent(new ByteArrayInputStream(bytes), encoding, bytes.length))
                .when(storage).open(anyString());
    }

    @Test
    void the_typed_content_alone_is_kept_when_there_is_no_file() {
        when(provider.getIfAvailable()).thenReturn(storage);
        assertThat(extractor.text(version("  Texte saisi  ", null))).isEqualTo("Texte saisi");
    }

    @Test
    void a_pdf_file_is_read() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText("Bonjour GED");
                cs.endText();
            }
            doc.save(out);
        }
        stored(out.toByteArray(), null);
        assertThat(extractor.text(version("Saisi", "application/pdf"))).startsWith("Saisi\n\n").contains("Bonjour GED");
    }

    @Test
    void a_word_file_is_read() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XWPFDocument doc = new XWPFDocument()) {
            doc.createParagraph().createRun().setText("Proc\u00e9dure Word");
            doc.write(out);
        }
        stored(out.toByteArray(), null);
        assertThat(extractor.text(version(null,
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))).contains("Proc\u00e9dure Word");
    }

    @Test
    void a_compressed_text_file_is_read() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
            gz.write("Texte compress\u00e9".getBytes(StandardCharsets.UTF_8));
        }
        stored(out.toByteArray(), "gzip");
        assertThat(extractor.text(version("", "text/plain"))).isEqualTo("Texte compress\u00e9");
    }

    @Test
    void an_unknown_format_gives_nothing() {
        stored(new byte[] {1, 2, 3}, null);
        assertThat(extractor.text(version(null, "image/png"))).isEmpty();
        assertThat(extractor.text(version(null, null))).isEmpty();
    }

    @Test
    void an_unreadable_file_or_a_missing_storage_gives_only_the_content() {
        when(provider.getIfAvailable()).thenReturn(storage);
        when(storage.open(anyString())).thenThrow(new UnsupportedOperationException("non"));
        assertThat(extractor.text(version("Saisi", "application/pdf"))).isEqualTo("Saisi");

        when(provider.getIfAvailable()).thenReturn(null);
        assertThat(extractor.text(version("Saisi", "application/pdf"))).isEqualTo("Saisi");

        stored("pas un pdf".getBytes(StandardCharsets.UTF_8), null);
        assertThat(extractor.text(version("Saisi", "application/pdf"))).isEqualTo("Saisi");
    }

    @Test
    void too_much_text_or_too_big_a_file_is_bounded() throws Exception {
        when(provider.getIfAvailable()).thenReturn(null);
        assertThat(extractor.text(version("x".repeat(GedTextExtractor.MAX_TEXT + 10), null)))
                .hasSize(GedTextExtractor.MAX_TEXT);
        assertThat(GedTextExtractor.readCapped(new ByteArrayInputStream(new byte[10]), 4)).isNull();
        assertThat(GedTextExtractor.readCapped(new ByteArrayInputStream(new byte[3]), 4)).hasSize(3);
        assertThat(GedTextExtractor.extract(null, new byte[0])).isEmpty();
    }
}
