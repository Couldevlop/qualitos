package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Le texte d'un fichier de la GED, page par page quand le format en connaît.
 *
 * <p>PDF : une entrée par page, pour que le passage cité porte sa page.
 * Traitement de texte (.docx) et texte brut : un seul bloc, sans page — la
 * pagination d'un .docx dépend de l'outil qui l'affiche, elle n'est pas dans le
 * fichier. Les autres formats (images, tableurs, présentations) ne se lisent pas
 * ici : ils ne produisent aucune suggestion.
 *
 * <p>La lecture s'arrête passé {@code cap} caractères : l'IA n'en lira pas plus,
 * et un document de plusieurs centaines de pages n'a pas à être extrait en entier.
 */
final class DocumentTextExtractor {

    static final String PDF = "application/pdf";
    static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final List<String> PLAIN = List.of("text/plain", "text/markdown", "text/csv");

    record Extracted(List<String> pages, boolean paginated) {
    }

    private DocumentTextExtractor() {
    }

    static Optional<Extracted> extract(String contentType, byte[] bytes, int cap) {
        if (contentType == null || bytes == null || bytes.length == 0) {
            return Optional.empty();
        }
        try {
            if (PDF.equals(contentType)) {
                return Optional.of(new Extracted(pdfPages(bytes, cap), true));
            }
            if (DOCX.equals(contentType)) {
                try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes));
                     XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
                    return Optional.of(new Extracted(List.of(clip(extractor.getText(), cap)), false));
                }
            }
            if (PLAIN.contains(contentType)) {
                return Optional.of(new Extracted(List.of(clip(new String(bytes, StandardCharsets.UTF_8), cap)), false));
            }
            return Optional.empty();
        } catch (IOException | RuntimeException unreadable) {
            // Fichier chiffré, corrompu ou non conforme : il ne fonde aucune suggestion.
            return Optional.empty();
        }
    }

    private static List<String> pdfPages(byte[] bytes, int cap) throws IOException {
        List<String> pages = new ArrayList<>();
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            int total = 0;
            for (int page = 1; page <= doc.getNumberOfPages() && total < cap; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String text = stripper.getText(doc);
                pages.add(text);
                total += text.length();
            }
        }
        return pages;
    }

    private static String clip(String text, int cap) {
        return text.length() <= cap ? text : text.substring(0, cap);
    }
}
