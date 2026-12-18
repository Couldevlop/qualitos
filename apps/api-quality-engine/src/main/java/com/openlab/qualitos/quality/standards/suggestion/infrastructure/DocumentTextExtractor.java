package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringWriter;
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
 *
 * <p>Un PDF se lit en UNE passe sur l'arbre des pages, bornée à {@link #MAX_PAGES}
 * pages et à une mémoire de travail fixe : relancer l'extraction page par page
 * reparcourait l'arbre à chaque page, et un fichier de quelques dizaines de
 * milliers de pages blanches — qui n'atteint jamais le plafond de caractères —
 * tenait le moteur plusieurs minutes.
 */
final class DocumentTextExtractor {

    static final String PDF = "application/pdf";
    static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    /** Au-delà, les pages ne sont pas lues : l'IA n'en lirait de toute façon que la tête. */
    static final int MAX_PAGES = 500;
    /** Mémoire de travail de PDFBox (flux décodés) : un flux qui la dépasse rend le fichier illisible. */
    static final long MAX_PDF_WORKING_MEMORY_BYTES = 32L * 1024 * 1024;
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
        try (PDDocument doc = Loader.loadPDF(bytes, null, null, null,
                MemoryUsageSetting.setupMainMemoryOnly(MAX_PDF_WORKING_MEMORY_BYTES).streamCache)) {
            PageSplitter splitter = new PageSplitter(cap);
            splitter.setStartPage(1);
            splitter.setEndPage(Math.min(doc.getNumberOfPages(), MAX_PAGES));
            splitter.writeText(doc, splitter.buffer);
            return splitter.pages;
        }
    }

    /**
     * Découpe le texte page par page au fil d'une seule passe. PDFBox ne visite
     * pas une page sans contenu : l'index de la liste reste celui de la page
     * (page − 1), les pages sautées y valent une chaîne vide. Le plafond de
     * caractères atteint, la page en cours devient la dernière lue.
     */
    private static final class PageSplitter extends PDFTextStripper {

        private final int cap;
        private final StringWriter buffer = new StringWriter();
        private final List<String> pages = new ArrayList<>();
        private int total;
        private int mark;

        private PageSplitter(int cap) {
            this.cap = cap;
        }

        @Override
        protected void endPage(PDPage page) throws IOException {
            super.endPage(page);
            output.flush();
            int number = getCurrentPageNo();
            while (pages.size() < number - 1) {
                pages.add("");
            }
            StringBuffer written = buffer.getBuffer();
            String text = written.substring(mark);
            mark = written.length();
            pages.add(text);
            total += text.length();
            if (total >= cap) {
                setEndPage(number);
            }
        }
    }

    private static String clip(String text, int cap) {
        return text.length() <= cap ? text : text.substring(0, cap);
    }
}
