package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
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
 * pages : relancer l'extraction page par page
 * reparcourait l'arbre à chaque page, et un fichier de quelques dizaines de
 * milliers de pages blanches — qui n'atteint jamais le plafond de caractères —
 * tenait le moteur plusieurs minutes.
 */
final class DocumentTextExtractor {

    static final String PDF = "application/pdf";
    static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    /** Au-delà, les pages ne sont pas lues : l'IA n'en lirait de toute façon que la tête. */
    static final int MAX_PAGES = 500;
    /**
     * Mémoire de travail de PDFBox pour les flux qu'il met en cache. Elle ne couvre pas
     * le décodage des flux de contenu pendant l'extraction : {@link BoundedPdfTextStripper}
     * borne celui-là, avec {@link #MAX_DECODED_CONTENT_BYTES}.
     */
    static final long MAX_PDF_WORKING_MEMORY_BYTES = 32L * 1024 * 1024;
    /** Volume cumulé de flux décompressés, à chaque usage, au-delà duquel le fichier n'est pas lu. */
    static final long MAX_DECODED_CONTENT_BYTES = 64L * 1024 * 1024;
    /** Nombre d'entrées au-delà duquel un .docx n'est pas lu. */
    static final int MAX_ARCHIVE_ENTRIES = 10_000;
    /**
     * Balises et attributs au-delà desquels un .docx n'est pas lu : POI bâtit un objet pour
     * chacun, si bien que leur nombre, plus que le volume, décide de la mémoire occupée.
     */
    static final int MAX_MARKUP = 2_000_000;
    /** Durée au-delà de laquelle l'extraction d'un PDF est abandonnée. */
    static final Duration MAX_EXTRACTION_TIME = Duration.ofSeconds(15);
    private static final List<String> PLAIN = List.of("text/plain", "text/markdown", "text/csv");

    record Extracted(List<String> pages, boolean paginated) {
    }

    private DocumentTextExtractor() {
    }

    static Optional<Extracted> extract(String contentType, byte[] bytes, int cap) {
        return extract(contentType, bytes, cap, MAX_DECODED_CONTENT_BYTES, MAX_EXTRACTION_TIME);
    }

    static Optional<Extracted> extract(String contentType, byte[] bytes, int cap, long maxDecodedBytes,
                                       Duration maxTime) {
        if (contentType == null || bytes == null || bytes.length == 0) {
            return Optional.empty();
        }
        try {
            if (PDF.equals(contentType)) {
                return Optional.of(new Extracted(pdfPages(bytes, cap, maxDecodedBytes, maxTime), true));
            }
            if (DOCX.equals(contentType)) {
                requireBoundedArchive(bytes, maxDecodedBytes);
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

    /**
     * Un .docx est une archive : elle est décompressée une première fois sans rien garder,
     * pour refuser celle qui grossirait au-delà des bornes avant que POI ne la charge. Le
     * lecteur est celui de POI : un autre pourrait ne pas voir les mêmes entrées.
     */
    static void requireBoundedArchive(byte[] bytes, long maxDecodedBytes) throws IOException {
        byte[] buffer = new byte[8192];
        long inflated = 0;
        int entries = 0;
        int markup = 0;
        try (ZipArchiveInputStream zip = new ZipArchiveInputStream(new ByteArrayInputStream(bytes))) {
            while (zip.getNextEntry() != null) {
                if (++entries > MAX_ARCHIVE_ENTRIES) {
                    throw new IOException("Archive aux entrées trop nombreuses");
                }
                for (int read = zip.read(buffer); read >= 0; read = zip.read(buffer)) {
                    inflated += read;
                    if (inflated > maxDecodedBytes) {
                        throw new IOException("Archive trop volumineuse une fois décompressée");
                    }
                    for (int i = 0; i < read; i++) {
                        if ((buffer[i] == '<' || buffer[i] == '=') && ++markup > MAX_MARKUP) {
                            throw new IOException("Document aux balises trop nombreuses");
                        }
                    }
                }
            }
        }
        if (entries == 0) {
            throw new IOException("Archive sans entrée lisible");
        }
    }

    private static List<String> pdfPages(byte[] bytes, int cap, long maxDecodedBytes, Duration maxTime)
            throws IOException {
        try (PDDocument doc = Loader.loadPDF(bytes, "", null, null,
                MemoryUsageSetting.setupMainMemoryOnly(MAX_PDF_WORKING_MEMORY_BYTES).streamCache)) {
            BoundedPdfTextStripper stripper = new BoundedPdfTextStripper(cap, maxDecodedBytes, maxTime);
            doc.setResourceCache(stripper.resourceCache());
            stripper.setStartPage(1);
            stripper.setEndPage(Math.min(doc.getNumberOfPages(), MAX_PAGES));
            stripper.writeText(doc, stripper.buffer);
            if (stripper.exceeded() != null) {
                throw stripper.exceeded();
            }
            return stripper.pages;
        }
    }

    private static String clip(String text, int cap) {
        return text.length() <= cap ? text : text.substring(0, cap);
    }
}
