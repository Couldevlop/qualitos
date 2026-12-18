package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.zip.InflaterInputStream;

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
     * le décodage des flux de contenu à la lecture : c'est {@link #MAX_DECODED_CONTENT_BYTES}
     * qui borne celui-là.
     */
    static final long MAX_PDF_WORKING_MEMORY_BYTES = 32L * 1024 * 1024;
    /**
     * Volume décompressé des flux de contenu (pages lues et formulaires qu'elles
     * appellent) au-delà duquel le fichier n'est pas lu : quelques centaines de Ko
     * compressés peuvent se décompresser en centaines de Mo, que l'extraction
     * parcourrait en entier. Le décompte lit les flux sans les garder en mémoire,
     * et s'arrête au plafond.
     */
    static final long MAX_DECODED_CONTENT_BYTES = 64L * 1024 * 1024;
    private static final int MAX_FORM_DEPTH = 10;
    /**
     * Facteur de décompression qu'on prête, au pire, à un flux qui n'est pas en
     * FlateDecode seul : PDFBox le décode alors en entier en mémoire, on ne l'y
     * laisse aller que si ce pire cas tient dans ce qui reste du plafond.
     */
    static final long WORST_CASE_EXPANSION = 4096;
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
        try (PDDocument doc = Loader.loadPDF(bytes, "", null, null,
                MemoryUsageSetting.setupMainMemoryOnly(MAX_PDF_WORKING_MEMORY_BYTES).streamCache)) {
            if (decodedContentExceeds(doc, MAX_DECODED_CONTENT_BYTES)) {
                throw new IOException("Flux de contenu décompressés au-delà du plafond de lecture");
            }
            PageSplitter splitter = new PageSplitter(cap);
            splitter.setStartPage(1);
            splitter.setEndPage(Math.min(doc.getNumberOfPages(), MAX_PAGES));
            splitter.writeText(doc, splitter.buffer);
            return splitter.pages;
        }
    }

    /**
     * Vrai si les flux de contenu des pages qui seront lues, et des formulaires
     * qu'elles appellent, dépassent {@code budget} octets une fois décompressés.
     */
    static boolean decodedContentExceeds(PDDocument doc, long budget) throws IOException {
        Set<COSStream> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        long left = budget;
        int read = 0;
        for (PDPage page : doc.getPages()) {
            if (++read > MAX_PAGES) {
                break;
            }
            Iterator<PDStream> streams = page.getContentStreams();
            while (streams.hasNext() && left >= 0) {
                COSStream stream = streams.next().getCOSObject();
                if (seen.add(stream)) {
                    left = consume(stream, left);
                }
            }
            PDResources resources = page.getResources();
            if (left >= 0 && resources != null) {
                left = forms(resources.getCOSObject(), left, seen, 0);
            }
            if (left < 0) {
                return true;
            }
        }
        return false;
    }

    private static long forms(COSDictionary resources, long budget, Set<COSStream> seen, int depth)
            throws IOException {
        if (resources == null || depth > MAX_FORM_DEPTH) {
            return budget;
        }
        COSDictionary xobjects = resources.getCOSDictionary(COSName.XOBJECT);
        if (xobjects == null) {
            return budget;
        }
        long left = budget;
        for (COSName name : xobjects.keySet()) {
            if (xobjects.getDictionaryObject(name) instanceof COSStream form
                    && COSName.FORM.equals(form.getCOSName(COSName.SUBTYPE)) && seen.add(form)) {
                left = consume(form, left);
                if (left >= 0) {
                    left = forms(form.getCOSDictionary(COSName.RESOURCES), left, seen, depth + 1);
                }
                if (left < 0) {
                    return left;
                }
            }
        }
        return left;
    }

    /**
     * Lit le flux décompressé sans le garder, et rend ce qui reste du budget (négatif
     * au-delà). Un flux en FlateDecode seul — le cas courant — est décompressé au fil
     * de l'eau ; un autre n'est décodé que si son pire cas tient dans le budget.
     */
    private static long consume(COSStream stream, long budget) throws IOException {
        COSBase filters = stream.getFilters();
        if (filters == null) {
            return budget - stream.getLength();
        }
        if (COSName.FLATE_DECODE.equals(filters)) {
            return drain(new InflaterInputStream(stream.createRawInputStream()), budget);
        }
        if (stream.getLength() > budget / WORST_CASE_EXPANSION) {
            return -1;
        }
        return drain(stream.createInputStream(), budget);
    }

    private static long drain(InputStream decoded, long budget) throws IOException {
        long left = budget;
        byte[] chunk = new byte[8192];
        try (InputStream in = decoded) {
            int n;
            while ((n = in.read(chunk)) > 0) {
                left -= n;
                if (left < 0) {
                    return left;
                }
            }
        }
        return left;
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
