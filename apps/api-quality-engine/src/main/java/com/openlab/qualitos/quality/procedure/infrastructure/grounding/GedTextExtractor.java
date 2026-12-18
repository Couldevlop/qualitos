package com.openlab.qualitos.quality.procedure.infrastructure.grounding;

import com.openlab.qualitos.quality.docs.DocumentBlob;
import com.openlab.qualitos.quality.docs.DocumentVersion;
import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/**
 * Le texte d'une version de la GED : son contenu saisi, puis celui de son fichier
 * (PDF, Word, texte). Un fichier illisible, trop lourd ou d'un autre format ne donne
 * rien, sans faire échouer l'alimentation des autres.
 */
@Component
public class GedTextExtractor {

    /** Borne du texte versé par document : le corpus sert à citer, pas à archiver. */
    static final int MAX_TEXT = 200_000;
    /** Au-delà, le fichier n'est pas lu : une archive de plusieurs dizaines de Mo n'est pas une procédure. */
    static final int MAX_FILE_BYTES = 20 * 1024 * 1024;

    private static final Logger log = LoggerFactory.getLogger(GedTextExtractor.class);
    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private final ObjectProvider<ObjectStorage> storageProvider;

    public GedTextExtractor(ObjectProvider<ObjectStorage> storageProvider) {
        this.storageProvider = storageProvider;
    }

    public String text(DocumentVersion v) {
        StringBuilder sb = new StringBuilder();
        if (v.getContent() != null && !v.getContent().isBlank()) {
            sb.append(v.getContent().trim());
        }
        DocumentBlob blob = v.getBlob();
        ObjectStorage storage = storageProvider.getIfAvailable();
        if (blob != null && storage != null) {
            String file = fileText(storage, blob);
            if (!file.isBlank()) {
                if (!sb.isEmpty()) {
                    sb.append("\n\n");
                }
                sb.append(file.trim());
            }
        }
        String t = sb.toString();
        return t.length() > MAX_TEXT ? t.substring(0, MAX_TEXT) : t;
    }

    private String fileText(ObjectStorage storage, DocumentBlob blob) {
        try (ObjectStorage.StoredContent content = storage.open(blob.getObjectKey())) {
            InputStream in = "gzip".equalsIgnoreCase(content.contentEncoding())
                    ? new GZIPInputStream(content.body()) : content.body();
            byte[] bytes = readCapped(in, MAX_FILE_BYTES);
            return bytes == null ? "" : extract(blob.getContentType(), bytes);
        } catch (IOException | RuntimeException e) {
            log.warn("Texte d'un fichier GED illisible pour le corpus RAG ({})", e.getClass().getSimpleName());
            return "";
        }
    }

    /** Lit au plus {@code cap} octets ; {@code null} si le flux en porte davantage. */
    static byte[] readCapped(InputStream in, int cap) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int total = 0;
        int n;
        while ((n = in.read(buf)) != -1) {
            total += n;
            if (total > cap) {
                return null;
            }
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    static String extract(String contentType, byte[] bytes) throws IOException {
        String type = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        if (type.equals("application/pdf")) {
            try (PDDocument pdf = Loader.loadPDF(bytes)) {
                return new PDFTextStripper().getText(pdf);
            }
        }
        if (type.equals(DOCX)) {
            try (XWPFWordExtractor x = new XWPFWordExtractor(new XWPFDocument(new ByteArrayInputStream(bytes)))) {
                return x.getText();
            }
        }
        if (type.startsWith("text/")) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
        return "";
    }
}
