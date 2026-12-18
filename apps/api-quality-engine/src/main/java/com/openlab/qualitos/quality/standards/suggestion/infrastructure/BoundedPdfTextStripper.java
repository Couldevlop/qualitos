package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.filter.FilterFactory;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.apache.pdfbox.pdmodel.font.PDType3CharProc;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.form.PDTransparencyGroup;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.util.Matrix;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringWriter;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * L'extraction du texte d'un PDF, page par page, sous trois bornes qui s'appliquent
 * là où PDFBox traite réellement les flux — page, formulaire, groupe de
 * transparence, glyphe Type3, apparence d'annotation, police — et à CHAQUE usage : un
 * formulaire appelé mille fois compte mille fois. Une police se compte quand PDFBox la
 * décode : au chargement dans {@link #resourceCache()} pour une police indirecte de
 * ressources qui passent par ce cache, chargée une seule fois ; à chaque usage pour une
 * police directe ou hors de ce cache ({@code Tf}) et pour une police portée par un état
 * graphique ({@code gs}), que PDFBox recharge à chaque fois.
 * <ul>
 *   <li>un volume cumulé de flux décompressés ({@code budgetBytes}) : quelques
 *       centaines de Ko compressés peuvent se décompresser en centaines de Mo ;</li>
 *   <li>une profondeur d'imbrication ({@link #MAX_NESTING}) : au-delà, le fichier est
 *       refusé, pas tronqué ;</li>
 *   <li>une durée ({@code maxTime}).</li>
 * </ul>
 * Chaque flux est mesuré avant d'être traité, en le décompressant au fil de l'eau
 * vers un compteur qui s'arrête au plafond ; seuls les filtres sans perte du
 * texte (Flate, LZW, ASCII85, ASCIIHex, RunLength) sont admis, en chaîne comprise.
 * Les motifs de pavage ne sont pas parcourus par l'extraction de texte (aucun
 * opérateur de remplissage n'y est enregistré).
 *
 * <p>PDFBox ignore une erreur levée sous l'opérateur {@code Do} et passe au suivant :
 * le premier dépassement est donc retenu, chaque traitement suivant échoue aussitôt,
 * et {@link #exceeded()} le rend à l'appelant une fois la passe finie.
 */
class BoundedPdfTextStripper extends PDFTextStripper {

    /** Au-delà, une page, un formulaire ou un glyphe imbriqués font refuser le fichier. */
    static final int MAX_NESTING = 10;
    /** Mémoire d'un étage intermédiaire d'une chaîne de filtres (le dernier n'est que compté). */
    static final int MAX_INTERMEDIATE_BYTES = 16 * 1024 * 1024;
    static final Set<COSName> ADMITTED_FILTERS = Set.of(
            COSName.FLATE_DECODE, COSName.FLATE_DECODE_ABBREVIATION,
            COSName.LZW_DECODE, COSName.LZW_DECODE_ABBREVIATION,
            COSName.ASCII85_DECODE, COSName.ASCII85_DECODE_ABBREVIATION,
            COSName.ASCII_HEX_DECODE, COSName.ASCII_HEX_DECODE_ABBREVIATION,
            COSName.RUN_LENGTH_DECODE, COSName.RUN_LENGTH_DECODE_ABBREVIATION);

    /** Le fichier dépasse une borne de lecture : il ne fonde aucune suggestion. */
    static final class LimitExceededException extends IOException {
        LimitExceededException(String message) {
            super(message);
        }
    }

    final StringWriter buffer = new StringWriter();
    final List<String> pages = new ArrayList<>();
    private final int cap;
    private final long deadline;
    private long left;
    private int depth;
    private int total;
    private int mark;
    private LimitExceededException exceeded;
    private final CountingResourceCache resourceCache =
            new CountingResourceCache(font -> chargeFontStreams(font, 0));

    BoundedPdfTextStripper(int cap, long budgetBytes, Duration maxTime) {
        this.cap = cap;
        this.left = budgetBytes;
        this.deadline = System.nanoTime() + maxTime.toNanos();
    }

    /**
     * Le cache de ressources à installer sur le document pour la durée de l'extraction :
     * références fortes, et débit des flux d'une police indirecte à son chargement.
     */
    CountingResourceCache resourceCache() {
        return resourceCache;
    }

    /** Le premier dépassement constaté pendant la passe, ou {@code null}. */
    LimitExceededException exceeded() {
        return exceeded;
    }

    // ------------------------------------------------------------- découpe en pages

    /**
     * PDFBox ne visite pas une page sans contenu : l'index de la liste reste celui de
     * la page (page − 1), les pages sautées y valent une chaîne vide. Le plafond de
     * caractères atteint, la page en cours devient la dernière lue.
     */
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

    // ------------------------------------------------------------- bornes au traitement

    @Override
    public void processPage(PDPage page) throws IOException {
        // L'extraction commence toujours à la page 1 : seule la fin de la plage écarte une page.
        if (getCurrentPageNo() > getEndPage()) {
            super.processPage(page);
            return;
        }
        Iterator<PDStream> streams = page.getContentStreams();
        while (streams.hasNext()) {
            charge(streams.next().getCOSObject());
        }
        super.processPage(page);
    }

    @Override
    public void showForm(PDFormXObject form) throws IOException {
        depth++;
        try {
            enter(form.getCOSObject());
            super.showForm(form);
        } finally {
            depth--;
        }
    }

    @Override
    protected void processTransparencyGroup(PDTransparencyGroup group) throws IOException {
        depth++;
        try {
            enter(group.getCOSObject());
            super.processTransparencyGroup(group);
        } finally {
            depth--;
        }
    }

    @Override
    protected void processType3Stream(PDType3CharProc charProc, Matrix textRenderingMatrix) throws IOException {
        depth++;
        try {
            enter(charProc.getCOSObject());
            super.processType3Stream(charProc, textRenderingMatrix);
        } finally {
            depth--;
        }
    }

    @Override
    protected void processAnnotation(PDAnnotation annotation, PDAppearanceStream appearance) throws IOException {
        depth++;
        try {
            enter(appearance.getCOSObject());
            super.processAnnotation(annotation, appearance);
        } finally {
            depth--;
        }
    }

    @Override
    protected void processOperator(Operator operator, List<COSBase> operands) throws IOException {
        checkTime();
        if (exceeded != null) {
            throw exceeded;
        }
        if (!operands.isEmpty() && operands.get(0) instanceof COSName name) {
            if ("Tf".equals(operator.getName())) {
                chargeFont(getResources(), name);
            } else if ("gs".equals(operator.getName())) {
                chargeStateFont(getResources(), name);
            }
        }
        super.processOperator(operator, operands);
    }

    /**
     * Une police que PDFBox va recharger à ce {@code Tf} : directe (sans clé de cache), ou
     * indirecte dans des ressources construites sans {@link #resourceCache()} (certaines
     * ressources de formulaire, de motif ou de police Type3). Une police indirecte de
     * ressources qui passent par ce cache y est comptée à son chargement.
     */
    void chargeFont(PDResources resources, COSName name) throws IOException {
        if (resources == null
                || !(resources.getCOSObject().getCOSDictionary(COSName.FONT) instanceof COSDictionary fonts)) {
            return;
        }
        COSBase entry = fonts.getItem(name);
        if (entry instanceof COSObject indirect && resources.getResourceCache() != resourceCache) {
            entry = indirect.getObject();
        }
        if (entry instanceof COSDictionary font) {
            chargeFontStreams(font, 0);
        }
    }

    /**
     * La police d'un état graphique ({@code /Font [police taille]}) : PDFBox la crée à
     * chaque {@code gs}, hors de tout cache.
     */
    void chargeStateFont(PDResources resources, COSName name) throws IOException {
        if (resources != null
                && resources.getCOSObject().getCOSDictionary(COSName.EXT_G_STATE) instanceof COSDictionary states
                && states.getDictionaryObject(name) instanceof COSDictionary state
                && state.getDictionaryObject(COSName.FONT) instanceof COSArray setting
                && setting.size() > 0 && setting.getObject(0) instanceof COSDictionary font) {
            chargeFontStreams(font, 0);
        }
    }

    /**
     * Débite du budget les flux qu'en chargeant cette police PDFBox décode : programme
     * de police (FontFile, FontFile2, FontFile3), table /ToUnicode, CMap d'encodage
     * embarquée, et les mêmes flux de la police descendante d'une Type0.
     */
    void chargeFontStreams(COSDictionary font, int level) throws IOException {
        chargeIfStream(font.getDictionaryObject(COSName.TO_UNICODE));
        chargeIfStream(font.getDictionaryObject(COSName.ENCODING));
        chargeIfStream(font.getDictionaryObject(COSName.CID_TO_GID_MAP));
        if (font.getDictionaryObject(COSName.FONT_DESC) instanceof COSDictionary descriptor) {
            chargeIfStream(descriptor.getDictionaryObject(COSName.FONT_FILE));
            chargeIfStream(descriptor.getDictionaryObject(COSName.FONT_FILE2));
            chargeIfStream(descriptor.getDictionaryObject(COSName.FONT_FILE3));
        }
        // Une Type0 n'a qu'une police descendante, qui n'en a pas elle-même.
        if (level == 0 && font.getDictionaryObject(COSName.DESCENDANT_FONTS) instanceof COSArray descendants
                && descendants.size() > 0 && descendants.getObject(0) instanceof COSDictionary descendant) {
            chargeFontStreams(descendant, 1);
        }
    }

    private void chargeIfStream(COSBase value) throws IOException {
        if (value instanceof COSStream stream) {
            charge(stream);
        }
    }

    private void enter(COSStream stream) throws IOException {
        if (depth > MAX_NESTING) {
            throw fail("Imbrication de flux au-delà de " + MAX_NESTING + " niveaux");
        }
        charge(stream);
    }

    /** Débite du budget le volume décompressé de ce flux, à cet usage. */
    void charge(COSStream stream) throws IOException {
        if (exceeded != null) {
            throw exceeded;
        }
        checkTime();
        left -= decodedSize(stream, left);
    }

    private void checkTime() throws LimitExceededException {
        if (System.nanoTime() - deadline > 0) {
            throw fail("Extraction plus longue que le délai admis");
        }
    }

    private LimitExceededException fail(String message) {
        if (exceeded == null) {
            exceeded = new LimitExceededException(message);
        }
        return exceeded;
    }

    /** Le volume décompressé du flux, mesuré au fil de l'eau ; au-delà de {@code limit}, refus. */
    long decodedSize(COSStream stream, long limit) throws IOException {
        List<COSName> filters = new PDStream(stream).getFilters();
        if (filters.isEmpty()) {
            if (stream.getLength() > limit) {
                throw fail("Flux de contenu au-delà du plafond de lecture");
            }
            return stream.getLength();
        }
        for (COSName filter : filters) {
            if (!ADMITTED_FILTERS.contains(filter)) {
                throw fail("Filtre de flux de contenu non admis : " + filter.getName());
            }
        }
        InputStream in = stream.createRawInputStream();
        try {
            for (int i = 0; ; i++) {
                boolean last = i == filters.size() - 1;
                Sink out = new Sink(last ? limit : Math.min(limit, MAX_INTERMEDIATE_BYTES), !last);
                try {
                    FilterFactory.INSTANCE.getFilter(filters.get(i)).decode(in, out, stream, i);
                } catch (IOException decoding) {
                    if (!out.overflow) {
                        throw decoding;
                    }
                }
                if (out.overflow) {
                    throw fail("Flux de contenu décompressé au-delà du plafond de lecture");
                }
                if (last) {
                    return out.count;
                }
                in.close();
                in = new ByteArrayInputStream(out.kept.toByteArray());
            }
        } finally {
            in.close();
        }
    }

    /** Compte ce que le filtre écrit, et ne le garde que pour l'étage suivant d'une chaîne. */
    private final class Sink extends OutputStream {

        private final long limit;
        private final ByteArrayOutputStream kept;
        private long count;
        private boolean overflow;

        private Sink(long limit, boolean keep) {
            this.limit = limit;
            this.kept = keep ? new ByteArrayOutputStream() : null;
        }

        @Override
        public void write(int b) throws IOException {
            write(new byte[]{(byte) b}, 0, 1);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            count += len;
            if (count > limit) {
                overflow = true;
                throw new IOException("plafond de décompression atteint");
            }
            checkTime();
            if (kept != null) {
                kept.write(b, off, len);
            }
        }
    }
}
