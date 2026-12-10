package com.openlab.qualitos.quality.dmaic.resolution.infrastructure;

import com.openlab.qualitos.quality.dmaic.resolution.application.ClaimReport;
import com.openlab.qualitos.quality.dmaic.resolution.application.ResolutionPorts;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Met en page le rapport d'action corrective client, dans l'ordre que
 * l'application lui donne : en-tête de la réclamation, puis les cinq étapes D,
 * M, A, I, C, chacune faite des blocs que l'application y a rangés.
 *
 * <p>Le moteur ne connaît AUCUNE règle métier : il sait dessiner un bloc de
 * questions, un texte, un tableau d'actions, des schémas, une liste de cases
 * cochées — c'est tout. Ce qui paraît et dans quel ordre se décide dans
 * {@code ResolutionService}.
 *
 * <p>Une question sans réponse est écrite « Non renseigné » plutôt que tue : le
 * client doit voir ce qui manque, pas deviner. Ce qui est facultatif n'arrive
 * tout simplement pas jusqu'ici quand c'est vide.
 *
 * <p>Polices standard seulement (aucune dépendance à la machine) ; le texte est
 * ramené au jeu WinAnsi, qui garde les accents français.
 */
public class PdfBoxClaimReportRenderer implements ResolutionPorts.ClaimReportRenderer {

    private static final float[] INDIGO = {0.224f, 0.286f, 0.671f};
    private static final float[] INK = {0.102f, 0.102f, 0.180f};
    private static final float[] MUTED = {0.45f, 0.45f, 0.50f};
    private static final float[] PANEL = {0.96f, 0.97f, 0.99f};

    static final float MARGIN = 48f;
    static final float WIDTH = PDRectangle.A4.getWidth();
    private static final float HEIGHT = PDRectangle.A4.getHeight();
    private static final float CONTENT_W = WIDTH - 2 * MARGIN;
    private static final int WRAP = 100;
    /** La hauteur qu'une plaque de schéma peut occuper : une page, sous son énoncé. */
    private static final float PLATE_H = HEIGHT - 2 * MARGIN - 40f;
    /** Caractères d'une valeur d'en-tête sur sa demi-largeur. */
    private static final int PAIR_MAX = 30;
    /** Caractères d'une valeur d'en-tête sur toute la largeur. */
    private static final int WIDE_MAX = 80;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Le titre du rapport, tel que le client le nomme. */
    static final String TITLE = "DMAIC report";

    static final String EMPTY = "Non renseigné";

    @Override
    public byte[] render(ClaimReport r) {
        try (PDDocument doc = new PDDocument()) {
            Writer w = new Writer(doc);
            doc.getDocumentInformation().setTitle(sanitize(TITLE
                    + (r.claimNumber() == null ? "" : " " + r.claimNumber())));
            doc.getDocumentInformation().setProducer("QualitOS");

            w.text(w.bold, 18, INDIGO, TITLE);
            w.y -= 8;
            w.rule();
            w.y -= 18;
            header(w, r);

            for (ClaimReport.Step step : r.steps()) {
                w.step(step.title());
                for (ClaimReport.Block block : step.blocks()) {
                    block(w, block);
                }
            }

            w.flux.close();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("claim report rendering failed", e);
        }
    }

    /** Dessine un bloc, quel qu'il soit. Le {@code switch} couvre la hiérarchie scellée. */
    private static void block(Writer w, ClaimReport.Block block) throws IOException {
        switch (block) {
            case ClaimReport.Questions q -> answers(w, q.answers());
            case ClaimReport.Prose p -> {
                w.label(p.label());
                w.body(p.text());
            }
            case ClaimReport.Actions a -> {
                w.label(a.label());
                actionTable(w, a.lines());
            }
            case ClaimReport.Figures f -> {
                // L'INTITULE NE RESTE PAS SEUL EN BAS DE PAGE : on reserve de quoi
                // ecrire l'intitule ET poser le premier schema. Ecrit d'abord, il
                // annoncait un diagramme que la page suivante seule portait.
                w.room(Math.min(28f + premiere(w, f.figures()), HEIGHT - 2 * MARGIN));
                w.label(f.label());
                figures(w, f.figures());
            }
            case ClaimReport.Checks c -> {
                w.label(c.label());
                for (String item : c.items()) {
                    w.paragraph("- " + item, INK, w.regular, 9.5f);
                }
                w.y -= 6;
            }
        }
    }

    /** L'énoncé du schéma, ou le dire quand il n'y en a pas. */
    private static String caption(ClaimReport.Figure f) {
        return f.caption() == null || f.caption().isBlank() ? "(sans énoncé)" : f.caption();
    }

    /**
     * La hauteur à réserver avec l'intitulé d'un bloc de schémas.
     *
     * <p>Plafonnée à ce qu'une PLAQUE occupe, et non le schéma entier : une
     * arête chargée vaut plusieurs pages, et réserver sa hauteur totale
     * renvoyait l'intitulé sur une page vide, loin de son schéma.
     */
    private static float premiere(Writer w, List<ClaimReport.Figure> figures) throws IOException {
        if (figures.isEmpty()) {
            return 14f;
        }
        return Math.min(ClaimReportFigures.heightOf(figures.get(0), w.regular, MARGIN, CONTENT_W),
                PLATE_H) + 16f;
    }

    /**
     * Les schémas d'un bloc, chacun d'un seul tenant.
     *
     * <p>UNE FIGURE NE SE COUPE PAS : elle vaut par sa forme, et une arête dont
     * la moitié des branches passe à la page suivante ne montre plus rien. Elle
     * est donc placée entière — sauf si elle est plus haute qu'une page, auquel
     * cas aucune place ne suffirait.
     */
    private static void figures(Writer w, List<ClaimReport.Figure> figures) throws IOException {
        if (figures.isEmpty()) {
            w.body(null);
            return;
        }
        for (ClaimReport.Figure figure : figures) {
            if (figure.nodes().isEmpty()) {
                w.room(40f);
                w.sub(caption(figure));
                w.paragraph("Ouvert, mais laissé vide.", MUTED, w.regular, 9f);
                w.y -= 6;
                continue;
            }
            if (figure.kind() != ClaimReport.FigureKind.FISHBONE) {
                w.room(Math.min(ClaimReportFigures.heightOf(figure, w.regular, MARGIN, CONTENT_W) + 16f,
                        HEIGHT - 2 * MARGIN));
                w.sub(caption(figure));
                ladder(w, figure);
                w.y -= 8;
                continue;
            }
            // Une arête ne se coupe pas en route : on la découpe AVANT, en
            // plaques qui tiennent chacune sous son énoncé.
            for (ClaimReport.Figure plaque
                    : ClaimReportFigures.plates(figure, w.regular, MARGIN, CONTENT_W, PLATE_H)) {
                float corps = ClaimReportFigures.heightOf(plaque, w.regular, MARGIN, CONTENT_W);
                w.room(corps + 16f);
                w.sub(caption(plaque));
                ClaimReportFigures.Bone plan =
                        ClaimReportFigures.layout(plaque, w.regular, MARGIN, CONTENT_W);
                w.y -= ClaimReportFigures.drawBone(w.flux, plaque, plan, w.bold, w.regular, w.y, w);
                w.y -= 8;
            }
        }
    }

    /**
     * La descente des 5 pourquoi, barreau par barreau.
     *
     * <p>Un barreau ne se coupe JAMAIS entre deux pages : un « pourquoi » à
     * cheval sur une coupure perdrait son rang, qui est tout ce qui le relie à
     * la question précédente.
     */
    private static void ladder(Writer w, ClaimReport.Figure figure) throws IOException {
        float largeur = CONTENT_W - 36;
        float x = MARGIN + 18;
        boolean premier = true;
        for (ClaimReport.Node node : figure.nodes()) {
            List<String> lignes = ClaimReportFigures.rungLines(node, w.regular, largeur);
            float besoin = ClaimReportFigures.rungHeight(lignes) + ClaimReportFigures.RUNG_GAP;
            if (w.y - besoin < MARGIN) {
                w.newPage();
                premier = true;
            }
            w.y -= ClaimReportFigures.drawRung(w.flux, node, lignes, w.bold, w.regular, x, largeur,
                    w.y, premier, w);
            premier = false;
        }
    }

    /**
     * Les actions en TABLEAU, aux colonnes du registre CAPA : intitulé, nature,
     * criticité, statut, responsable, date de clôture.
     *
     * <p>La sixième colonne portait l'ÉCHÉANCE. Sur un rapport qui se lit une
     * fois le problème traité, la date attendue n'apprend plus rien ; ce qu'un
     * client vient y vérifier, c'est QUAND l'action a été close.
     *
     * <p>UNE SEPTIÈME COLONNE PORTAIT L'AVANCEMENT, en pourcentage. Elle a été
     * retirée des deux tableaux — confinement et CAPA. Le statut le dit déjà, et
     * mieux : « Close » et « 100 % » se répètent, tandis que « En cours » et
     * « 50 % » invitent un client à discuter un chiffre d'avancement interne sur
     * un document qui lui rend compte d'un problème traité. La largeur libérée
     * va à l'intitulé, le seul texte du tableau qui se replie.
     *
     * <p>L'intitulé passe à la ligne dans sa colonne ; la hauteur de la ligne
     * suit. Un tableau qui ne tient pas sur la page se poursuit à la suivante,
     * en-tête réécrit.
     */
    private static void actionTable(Writer w, List<ClaimReport.Action> actions) throws IOException {
        if (actions.isEmpty()) {
            w.body(null);
            return;
        }
        float[] widths = {0.37f, 0.12f, 0.11f, 0.12f, 0.16f, 0.12f};
        String[] headers = {"Intitulé", "Nature", "Criticité", "Statut", "Responsable",
                "Date de clôture"};
        w.tableHead(headers, widths);
        for (ClaimReport.Action a : actions) {
            w.tableRow(new String[]{
                    orEmpty(a.action()),
                    orDash(a.type()),
                    orDash(a.criticity()),
                    orDash(a.status()),
                    orDash(a.responsible()),
                    orDash(date(a.doneOn()))}, widths, headers);
        }
        w.y -= 6;
    }

    /** Une case vide se lit « — » : dans un tableau, « Non renseigné » déborde. */
    private static String orDash(String s) {
        return s == null || s.isBlank() ? "—" : s;
    }

    /** Une question du modèle, puis sa réponse (ou « Non renseigné »). */
    private static void answers(Writer w, List<ClaimReport.Answer> answers) throws IOException {
        if (answers.isEmpty()) {
            w.body(null);
        }
        for (ClaimReport.Answer a : answers) {
            w.label(a.question());
            w.body(a.answer());
        }
    }

    private static String orEmpty(String s) {
        return s == null || s.isBlank() ? EMPTY : s;
    }

    private static void header(Writer w, ClaimReport r) throws IOException {
        String[][] rows = {
                {"Client", r.clientName(), "Réclamation n°", r.claimNumber()},
                {"Propriétaire", r.ownerName(), "Date de création", date(r.openedOn())},
                {"Sévérité", r.severity(), "Date de fermeture", date(r.closedOn())}};
        // LE NOM DU PROJET A SA LIGNE ENTIÈRE, comme le type de défaillance :
        // sur une demi-largeur, il s'abrégeait d'un « … » dès la trentaine de
        // caractères — et un rapport client ne nomme pas à moitié ce dont il
        // traite.
        float height = (rows.length + 2) * 18f + 12f;
        w.panel(height);
        float y = w.y - 18;
        for (String[] row : rows) {
            w.pair(MARGIN + 12, y, row[0], row[1]);
            if (row[2] != null) {
                w.pair(MARGIN + CONTENT_W / 2 + 6, y, row[2], row[3]);
            }
            y -= 18;
        }
        w.wide(MARGIN + 12, y, "Projet", r.projectName());
        w.wide(MARGIN + 12, y - 18, "Type de défaillance", r.failureType());
        w.y -= height + 16;
    }

    private static String date(LocalDate d) {
        return d == null ? null : DATE.format(d);
    }

    /** Le curseur d'écriture : une page ouverte et la hauteur où l'on écrit. */
    private static final class Writer implements ClaimReportFigures.Pen {
        private final PDDocument doc;
        private final PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        private final PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        private PDPageContentStream flux;
        private float y;

        Writer(PDDocument doc) throws IOException {
            this.doc = doc;
            newPage();
        }

        void newPage() throws IOException {
            if (flux != null) {
                flux.close();
            }
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            flux = new PDPageContentStream(doc, page);
            y = HEIGHT - MARGIN;
        }

        void room(float needed) throws IOException {
            if (y - needed < MARGIN) {
                newPage();
            }
        }

        void step(String title) throws IOException {
            room(48);
            y -= 10;
            text(bold, 13, INDIGO, title);
            y -= 6;
            rule();
            y -= 16;
        }

        /**
         * Un libellé, replié sur autant de lignes qu'il en faut.
         *
         * <p>Il se mesure à la police GRASSE dont il est écrit, et non à la
         * police courante : à taille égale la grasse est plus large, et un
         * repli calculé sur la maigre laisse encore déborder. Les questions des
         * cinq étapes sont les plus longues ; sans repli, la fin du libellé
         * sortait de la page et la question devenait illisible alors même
         * qu'elle doit figurer au rapport.
         */
        void label(String s) throws IOException {
            for (String ligne : wrapTo(bold, s, CONTENT_W, 9.5f)) {
                room(28);
                text(bold, 9.5f, INK, ligne);
                y -= 14;
            }
        }

        void sub(String s) throws IOException {
            room(24);
            text(bold, 9, MUTED, s);
            y -= 13;
        }

        void body(String s) throws IOException {
            if (s == null || s.isBlank()) {
                paragraph(EMPTY, MUTED, regular, 9.5f);
            } else {
                paragraph(s, INK, regular, 9.5f);
            }
            y -= 6;
        }

        void paragraph(String s, float[] color, PDType1Font font, float size) throws IOException {
            for (String line : s.split("\\R")) {
                for (String part : wrap(line)) {
                    room(14);
                    at(font, size, color, MARGIN + 10, y, part);
                    y -= 12.5f;
                }
            }
        }

        void text(PDType1Font font, float size, float[] color, String s) throws IOException {
            at(font, size, color, MARGIN, y, s);
        }

        /** Une clé et sa valeur sur une demi-largeur ; une valeur trop longue est abrégée. */
        void pair(float x, float atY, String key, String value) throws IOException {
            field(x, atY, key, value, PAIR_MAX);
        }

        void wide(float x, float atY, String key, String value) throws IOException {
            field(x, atY, key, value, WIDE_MAX);
        }

        private void field(float x, float atY, String key, String value, int max) throws IOException {
            at(bold, 8.5f, MUTED, x, atY, key);
            String v = value == null || value.isBlank() ? "—" : value;
            at(regular, 9.5f, INK, x + 96, atY, v.length() > max ? v.substring(0, max - 1) + "…" : v);
        }

        void panel(float height) throws IOException {
            room(height + 10);
            flux.setNonStrokingColor(PANEL[0], PANEL[1], PANEL[2]);
            flux.addRect(MARGIN, y - height, CONTENT_W, height);
            flux.fill();
        }

        /** La hauteur d'une ligne de tableau : une ligne de texte, un peu d'air. */
        private static final float ROW_PAD = 5f;
        private static final float ROW_LINE = 11f;
        private static final float CELL_FONT = 8.5f;

        /** Le filet et les libellés de l'en-tête du tableau. */
        void tableHead(String[] headers, float[] widths) throws IOException {
            room(46);
            float x = MARGIN;
            float height = ROW_LINE + 2 * ROW_PAD;
            flux.setNonStrokingColor(PANEL[0], PANEL[1], PANEL[2]);
            flux.addRect(MARGIN, y - height, CONTENT_W, height);
            flux.fill();
            for (int i = 0; i < headers.length; i++) {
                at(bold, 7.5f, MUTED, x + 4, y - ROW_PAD - ROW_LINE + 3, headers[i]);
                x += widths[i] * CONTENT_W;
            }
            y -= height;
            line();
        }

        /**
         * Une ligne : chaque case passe à la ligne dans sa colonne, et la hauteur
         * de la ligne suit la case la plus haute. Une ligne qui ne tient pas sur
         * la page ouvre la suivante et réécrit l'en-tête.
         */
        void tableRow(String[] cells, float[] widths, String[] headers) throws IOException {
            List<List<String>> wrapped = new ArrayList<>(cells.length);
            int lignes = 1;
            for (int i = 0; i < cells.length; i++) {
                List<String> parts = wrapTo(regular, cells[i], widths[i] * CONTENT_W - 8, CELL_FONT);
                wrapped.add(parts);
                lignes = Math.max(lignes, parts.size());
            }
            float height = lignes * ROW_LINE + 2 * ROW_PAD;
            if (y - height < MARGIN) {
                newPage();
                tableHead(headers, widths);
            }
            float x = MARGIN;
            for (int i = 0; i < wrapped.size(); i++) {
                float cellY = y - ROW_PAD - ROW_LINE + 3;
                for (String part : wrapped.get(i)) {
                    at(regular, CELL_FONT, INK, x + 4, cellY, part);
                    cellY -= ROW_LINE;
                }
                x += widths[i] * CONTENT_W;
            }
            y -= height;
            line();
        }

        /**
         * Les mots trop longs pour une colonne, coupés caractère à caractère : une
         * référence sans espace (« PN-7781-A-REV-C-LOT-20260421 ») débordait de sa
         * case et chevauchait la voisine.
         */
        private List<String> couper(PDType1Font font, String[] mots, float width, float size)
                throws IOException {
            List<String> sortie = new ArrayList<>(mots.length);
            for (String mot : mots) {
                String reste = mot;
                while (font.getStringWidth(reste) / 1000 * size > width && reste.length() > 1) {
                    int coupe = reste.length();
                    while (coupe > 1 && font.getStringWidth(reste.substring(0, coupe)) / 1000 * size > width) {
                        coupe--;
                    }
                    sortie.add(reste.substring(0, coupe));
                    reste = reste.substring(coupe);
                }
                sortie.add(reste);
            }
            return sortie;
        }

        /** Le filet fin qui sépare deux lignes de tableau. */
        private void line() throws IOException {
            flux.setStrokingColor(0.88f, 0.89f, 0.92f);
            flux.setLineWidth(0.6f);
            flux.moveTo(MARGIN, y);
            flux.lineTo(WIDTH - MARGIN, y);
            flux.stroke();
        }

        /** Le texte découpé pour tenir dans une largeur donnée, mesuré à sa propre police. */
        private List<String> wrapTo(PDType1Font font, String s, float width, float size)
                throws IOException {
            List<String> parts = new ArrayList<>();
            String rest = sanitize(s == null ? "" : s).strip();
            if (rest.isEmpty()) {
                parts.add("");
                return parts;
            }
            StringBuilder ligne = new StringBuilder();
            for (String mot : couper(font, rest.split("\\s+"), width, size)) {
                String essai = ligne.isEmpty() ? mot : ligne + " " + mot;
                if (font.getStringWidth(essai) / 1000 * size > width && !ligne.isEmpty()) {
                    parts.add(ligne.toString());
                    ligne = new StringBuilder(mot);
                } else {
                    ligne = new StringBuilder(essai);
                }
            }
            parts.add(ligne.toString());
            return parts;
        }

        void rule() throws IOException {
            flux.setStrokingColor(INDIGO[0], INDIGO[1], INDIGO[2]);
            flux.setLineWidth(1.2f);
            flux.moveTo(MARGIN, y);
            flux.lineTo(WIDTH - MARGIN, y);
            flux.stroke();
        }

        private void at(PDType1Font font, float size, float[] color, float x, float atY, String s)
                throws IOException {
            flux.beginText();
            flux.setFont(font, size);
            flux.setNonStrokingColor(color[0], color[1], color[2]);
            flux.newLineAtOffset(x, atY);
            flux.showText(sanitize(s));
            flux.endText();
        }

        // ---------- les gestes que les figures empruntent ----------

        @Override
        public void line(PDPageContentStream f, float[] color, float x1, float y1, float x2, float y2,
                         float w) throws IOException {
            f.setStrokingColor(color[0], color[1], color[2]);
            f.setLineWidth(w);
            f.moveTo(x1, y1);
            f.lineTo(x2, y2);
            f.stroke();
        }

        @Override
        public void rect(PDPageContentStream f, float[] color, float x, float atY, float w, float h)
                throws IOException {
            f.setNonStrokingColor(color[0], color[1], color[2]);
            f.addRect(x, atY, w, h);
            f.fill();
        }

        @Override
        public void text(PDPageContentStream f, PDType1Font font, float size, float[] color, float x,
                         float atY, String s) throws IOException {
            at(font, size, color, x, atY, s);
        }
    }

    static List<String> wrap(String line) {
        List<String> parts = new ArrayList<>();
        String rest = line.strip();
        if (rest.isEmpty()) {
            parts.add("");
            return parts;
        }
        while (rest.length() > WRAP) {
            int cut = rest.lastIndexOf(' ', WRAP);
            if (cut <= 0) {
                cut = WRAP;
            }
            parts.add(rest.substring(0, cut).stripTrailing());
            rest = rest.substring(cut).stripLeading();
        }
        parts.add(rest);
        return parts;
    }

    /**
     * Ramène au jeu WinAnsi des polices standard : le Latin-1 imprimable passe
     * tel quel (accents compris), le reste est dégradé plutôt que de faire
     * échouer le rendu.
     */
    static String sanitize(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if ((ch >= 32 && ch < 127) || (ch >= 160 && ch <= 255)) {
                b.append(ch);
            } else {
                switch (ch) {
                    case '’', '‘' -> b.append('\'');
                    case '“', '”' -> b.append('"');
                    case '–', '—' -> b.append(ch);
                    case '…' -> b.append(ch);
                    case 'œ' -> b.append("oe");
                    case 'Œ' -> b.append("OE");
                    case '\t' -> b.append(' ');
                    default -> b.append('?');
                }
            }
        }
        return b.toString();
    }
}
