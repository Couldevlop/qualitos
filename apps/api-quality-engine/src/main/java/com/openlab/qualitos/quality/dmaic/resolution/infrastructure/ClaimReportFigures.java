package com.openlab.qualitos.quality.dmaic.resolution.infrastructure;

import com.openlab.qualitos.quality.dmaic.resolution.application.ClaimReport;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Le tracé des schémas du rapport client : l'arête d'Ishikawa et la descente
 * des 5 pourquoi.
 *
 * <p>Un Ishikawa et une suite de pourquoi valent par leur FORME. L'arête montre
 * d'un coup d'œil quelle famille de causes est la plus chargée ; la descente
 * montre que chaque réponse répond à la précédente. Recopiés en lignes de
 * texte, ils perdent exactement ce qu'un lecteur vient y chercher.
 *
 * <p>La géométrie est CALCULÉE avant d'être tracée ({@link #heightOf}) : c'est
 * ce qui permet au moteur de mise en page de savoir si la figure tient sur la
 * page avant de l'y commencer. Une figure ne se coupe pas — une arête dont la
 * moitié des branches passe à la page suivante ne montre plus rien.
 */
final class ClaimReportFigures {

    private ClaimReportFigures() {}

    /** La largeur du cadre de l'énoncé, dans la tête du poisson. */
    static final float HEAD_W = 120f;
    /** La hauteur d'une ligne de texte dans une arête. */
    static final float LINE = 9f;
    /** La taille du texte des causes d'une arête. */
    static final float CAUSE_FONT = 7f;
    /** La taille des étiquettes de branche et de l'énoncé. */
    static final float LABEL_FONT = 7.5f;
    /** Le retrait d'un rang de sous-cause sur une branche. */
    static final float INDENT = 7f;
    /**
     * La part de la colonne qu'un retrait ne dépassera pas.
     *
     * <p>Une descente profonde pousserait sinon son dernier rang contre la
     * pointe de la branche voisine, sur une colonne qui ne fait déjà que 38
     * points au plus étroit. Passé ce plafond, les rangs continuent de se
     * distinguer par leur amorce, mais plus par leur retrait.
     */
    static final float INDENT_MAX = 0.4f;
    /** La hauteur d'une ligne de texte dans un barreau de descente. */
    static final float RUNG_LINE = 11f;
    /** La largeur du rail d'un barreau : ce qui est réservé à son intitulé. */
    static final float RAIL_W = 76f;
    /** L'espace du segment qui relie deux barreaux. */
    static final float RUNG_GAP = 8f;

    /** Le rail d'un barreau, par son code : ce qui s'écrit à gauche du cadre. */
    private static final Map<String, String> RAILS = Map.of(
            "FACT", "Constat",
            "ROOT", "Cause racine",
            "ACTION", "Action");

    // ---------- l'arête de poisson ----------

    /**
     * La géométrie d'une arête, calculée sans rien tracer : ses branches déjà
     * repliées sur leur colonne, et la hauteur qu'elle occupera.
     */
    record Bone(Map<String, List<Trait>> linesByBranch, float left, float right, float step,
                float halfUp, float halfDown) {

        float height() {
            return halfUp + halfDown;
        }
    }

    /**
     * Une ligne déjà repliée, avec le retrait auquel elle s'écrit.
     *
     * <p>Le retrait est CALCULÉ au plan, pas au tracé, et c'est ce qui garantit
     * que la largeur sur laquelle la ligne a été repliée est exactement celle
     * dont elle disposera : les deux se déduiraient séparément du rang, et
     * divergeraient au premier ajustement.
     *
     * @param texte   ce qui s'écrit, déjà replié
     * @param retrait le décalage par rapport au pied de la branche
     * @param amorce  vrai sur la PREMIÈRE ligne d'une sous-cause : c'est elle
     *                qui reçoit le trait de rattachement à sa cause parente
     */
    record Trait(String texte, float retrait, boolean amorce) {
    }

    /**
     * Le retrait d'un rang, borné à une part de sa colonne.
     *
     * <p>Le premier niveau ne se retire pas : c'est lui qui donne le bord.
     */
    static float retrait(int profondeur, float colonne) {
        return Math.min(Math.max(0, profondeur - 1) * INDENT, colonne * INDENT_MAX);
    }

    /**
     * Dispose les branches d'une arête.
     *
     * <p>Les causes sont repliées sur la largeur RÉELLE de leur colonne, mesurée
     * à la police : compter en caractères coupe en plein mot, et une colonne
     * d'arête est étroite. La hauteur se calcule sur le nombre de LIGNES, pas de
     * causes — sinon deux causes longues se chevauchent dès que l'une se replie.
     */
    static Bone layout(ClaimReport.Figure figure, PDType1Font font, float margin, float contentWidth)
            throws IOException {
        Map<String, List<ClaimReport.Node>> parBranche = new LinkedHashMap<>();
        // LES BRANCHES DECLAREES OUVRENT LE PLAN, et dans leur ordre. Une famille
        // restee vide garde ainsi son trait et son etiquette : deduite des seules
        // causes, elle disparaissait du schema, et un 6M dont deux familles
        // n'avaient rien se dessinait a quatre branches. Le lecteur ne pouvait
        // pas distinguer une famille exploree sans resultat d'une famille jamais
        // ouverte -- deux affirmations differentes sur l'analyse.
        for (String branche : figure.branches()) {
            parBranche.put(text(branche), new ArrayList<>());
        }
        for (ClaimReport.Node node : figure.nodes()) {
            parBranche.computeIfAbsent(text(node.group()), k -> new ArrayList<>()).add(node);
        }
        float left = margin + 18;
        // La tête est HORS de la zone des branches : une branche qui finissait
        // sous le cadre de l'énoncé le rendait illisible.
        float right = margin + contentWidth - HEAD_W - 14;
        float step = (right - left - 24f) / Math.max(1, parBranche.size());
        // La colonne d'écriture s'arrête avant la pointe de la branche suivante.
        float column = Math.max(38f, step - 23f);

        Map<String, List<Trait>> lignes = new LinkedHashMap<>();
        int hautMax = 0;
        int basMax = 0;
        int indice = 0;
        for (Map.Entry<String, List<ClaimReport.Node>> branche : parBranche.entrySet()) {
            List<Trait> repliees = new ArrayList<>();
            for (ClaimReport.Node cause : branche.getValue()) {
                // UNE LIGNE VIDE ENTRE DEUX CAUSES : sur une colonne etroite,
                // deux causes repliees se suivaient sans rupture et se lisaient
                // comme une seule phrase.
                if (!repliees.isEmpty()) {
                    repliees.add(new Trait("", 0f, false));
                }
                // Le retrait d'un rang est pris SUR la colonne : replier sur la
                // colonne entiere puis decaler ferait deborder la sous-cause de
                // la largeur meme de son retrait.
                float retrait = retrait(cause.depth(), column);
                boolean premiere = true;
                for (String part : wrap(cause.label(), font, CAUSE_FONT, column - retrait)) {
                    repliees.add(new Trait(part, retrait, premiere && retrait > 0f));
                    premiere = false;
                }
            }
            lignes.put(branche.getKey(), repliees);
            if (indice % 2 == 0) {
                hautMax = Math.max(hautMax, repliees.size());
            } else {
                basMax = Math.max(basMax, repliees.size());
            }
            indice++;
        }
        return new Bone(lignes, left, right, step, 30f + LINE * hautMax, 30f + LINE * basMax);
    }

    /**
     * DÉCOUPE une arête en plaques dont chacune tient dans la hauteur donnée.
     *
     * <p>Une arête se trace d'un seul tenant : elle n'a pas de ligne où se
     * couper. Au-delà d'une page, elle débordait donc PAR LE BAS, et les
     * branches du dessous disparaissaient — sur un rapport client qui doit
     * porter TOUTES les causes relevées, c'est la pire des issues, parce que
     * rien ne la signale.
     *
     * <p>On reprend donc les causes dans l'ordre, et on ouvre une nouvelle
     * plaque dès que la suivante ne tiendrait plus. Chaque plaque porte le même
     * énoncé : c'est le même diagramme, lu en deux fois.
     *
     * @param hauteur la hauteur disponible pour une plaque
     * @return au moins une plaque, toujours
     */
    static List<ClaimReport.Figure> plates(ClaimReport.Figure figure, PDType1Font font, float margin,
                                           float contentWidth, float hauteur) throws IOException {
        List<ClaimReport.Figure> plaques = new ArrayList<>();
        List<ClaimReport.Node> courante = new ArrayList<>();
        for (ClaimReport.Node noeud : figure.nodes()) {
            courante.add(noeud);
            if (courante.size() > 1
                    && heightOf(plaque(figure, courante), font, margin, contentWidth) > hauteur) {
                courante.remove(courante.size() - 1);
                int coupe = courante.size();
                // UNE DESCENTE NE SE COUPE PAS EN DEUX PLAQUES. Quand c'est une
                // SOUS-CAUSE qui ne tient plus, la couper ici laisserait sur la
                // plaque suivante un rang 2 retire d'un cran sous rien, amorce
                // partant d'une colonne vide : le lecteur verrait une cause en
                // retrait sans voir de quoi elle decoule. On reporte donc toute
                // la descente entamee, SA CAUSE DE PREMIER NIVEAU COMPRISE.
                //
                // Quand c'est une cause de premier niveau qui deborde, la
                // coupure tombe deja juste devant elle : il n'y a rien a
                // reporter, et toucher a ce cas-la casserait le cas courant.
                if (noeud.depth() > 1) {
                    int debut = coupe;
                    while (debut > 1 && courante.get(debut - 1).depth() > 1) {
                        debut--;
                    }
                    // La cause de premier niveau part AVEC sa descendance.
                    debut--;
                    if (debut >= 1) {
                        List<ClaimReport.Node> essai =
                                new ArrayList<>(courante.subList(debut, courante.size()));
                        essai.add(noeud);
                        // Une descente qui ne tient pas dans une plaque entiere
                        // se coupe tout de meme : perdre une cause serait pire
                        // que la montrer sans sa parente, et une plaque reportee
                        // sans etre remesuree deborderait de la page.
                        if (heightOf(plaque(figure, essai), font, margin, contentWidth) <= hauteur) {
                            coupe = debut;
                        }
                    }
                }
                plaques.add(plaque(figure, courante.subList(0, coupe)));
                List<ClaimReport.Node> suite =
                        new ArrayList<>(courante.subList(coupe, courante.size()));
                suite.add(noeud);
                courante = suite;
            }
        }
        plaques.add(plaque(figure, courante));
        return plaques;
    }

    /**
     * Une plaque garde l'enonce ET les branches du modele : c'est le meme
     * diagramme, lu en deux fois. Une plaque qui perdrait les branches
     * declarees n'y montrerait que les familles de ses propres causes.
     */
    private static ClaimReport.Figure plaque(ClaimReport.Figure modele, List<ClaimReport.Node> noeuds) {
        return new ClaimReport.Figure(modele.kind(), modele.caption(), List.copyOf(noeuds),
                modele.branches());
    }

    /**
     * Trace l'arête : une épine horizontale, des branches alternées au-dessus et
     * au-dessous comme le diagramme se dessine au tableau, l'énoncé dans la tête
     * du poisson à droite.
     *
     * @param top le haut de la figure
     * @return la hauteur consommée
     */
    static float drawBone(PDPageContentStream flux, ClaimReport.Figure figure, Bone plan,
                          PDType1Font bold, PDType1Font regular, float top, Pen pen) throws IOException {
        float epine = top - plan.halfUp();
        pen.line(flux, Pen.INK, plan.left(), epine, plan.right(), epine, 1.2f);

        List<String> enonce = wrap(figure.caption(), regular, LABEL_FONT, HEAD_W - 14f);
        float teteHauteur = Math.max(28f, 6f + LINE * enonce.size());
        pen.rect(flux, Pen.PANEL, plan.right(), epine - teteHauteur / 2, HEAD_W, teteHauteur);
        pen.rect(flux, Pen.INDIGO, plan.right(), epine - teteHauteur / 2, 2.5f, teteHauteur);
        float ligneTete = epine + teteHauteur / 2 - 10f;
        for (String part : enonce) {
            pen.text(flux, regular, LABEL_FONT, Pen.INK, plan.right() + 7, ligneTete, part);
            ligneTete -= LINE;
        }

        int indice = 0;
        for (Map.Entry<String, List<Trait>> branche : plan.linesByBranch().entrySet()) {
            boolean haut = indice % 2 == 0;
            float pied = plan.left() + 24f + plan.step() * indice;
            float pointe = pied - 20f;
            float sommet = haut ? epine + plan.halfUp() - 12f : epine - plan.halfDown() + 12f;
            pen.line(flux, Pen.MUTED, pied, epine, pointe, sommet, 0.9f);
            pen.text(flux, bold, LABEL_FONT, Pen.INDIGO, pointe, haut ? sommet + 4 : sommet - 9,
                    branche.getKey());
            // Les causes s'écrivent à DROITE du pied, donc hors du trait oblique :
            // écrites à la pointe, elles étaient barrées par leur propre branche.
            // Et elles se lisent de HAUT en BAS des deux côtés de l'épine.
            float causeY = haut ? sommet - LINE : epine - 12f;
            for (Trait ligne : branche.getValue()) {
                float x = pied + 3f + ligne.retrait();
                // L'AMORCE : un court trait de la colonne de la cause parente
                // jusqu'au libelle de la sous-cause. Le retrait seul ne suffit
                // pas — sur une colonne etroite, deux rangs decales de sept
                // points se lisent comme un alinea de mise en page, pas comme
                // une filiation. Le trait, lui, DIT que l'un repond a l'autre.
                if (ligne.amorce()) {
                    float depart = Math.max(pied + 3f, x - INDENT + 1f);
                    pen.line(flux, Pen.MUTED, depart, causeY + 2f, x - 1.5f, causeY + 2f, 0.6f);
                }
                pen.text(flux, regular, CAUSE_FONT, Pen.INK, x, causeY, ligne.texte());
                causeY -= LINE;
            }
            indice++;
        }
        return plan.height();
    }

    // ---------- la descente des 5 pourquoi ----------

    /** La hauteur d'un barreau, son texte déjà replié sur la largeur utile. */
    static float rungHeight(List<String> lines) {
        return 12f + RUNG_LINE * lines.size();
    }

    /** Le texte d'un barreau, replié sur la largeur de son cadre. */
    static List<String> rungLines(ClaimReport.Node node, PDType1Font font, float width) throws IOException {
        return wrap(node.label(), font, 9f, width - RAIL_W - 10f);
    }

    /**
     * Trace un barreau : un cadre, son rail à gauche, et le segment qui le relie
     * au précédent. La cause racine reçoit un rail indigo — une descente conclue
     * et une descente interrompue ne se lisent pas pareil.
     *
     * @return la hauteur consommée, segment de liaison compris
     */
    static float drawRung(PDPageContentStream flux, ClaimReport.Node node, List<String> lines,
                          PDType1Font bold, PDType1Font regular, float x, float width, float top,
                          boolean first, Pen pen) throws IOException {
        float y = top;
        if (!first) {
            pen.line(flux, Pen.MUTED, x + 16, y, x + 16, y - RUNG_GAP, 0.8f);
            y -= RUNG_GAP;
        }
        float hauteur = rungHeight(lines);
        boolean racine = "ROOT".equals(node.group());
        pen.rect(flux, Pen.PANEL, x, y - hauteur, width, hauteur);
        pen.rect(flux, racine ? Pen.INDIGO : Pen.MUTED, x, y - hauteur, 2.5f, hauteur);
        pen.text(flux, bold, 8f, racine ? Pen.INDIGO : Pen.MUTED, x + 8, y - 11f, rail(node));
        float ligneY = y - 11f;
        for (String part : lines) {
            pen.text(flux, regular, 9f, Pen.INK, x + RAIL_W, ligneY, part);
            ligneY -= RUNG_LINE;
        }
        return top - (y - hauteur);
    }

    /** Ce qui s'écrit sur le rail : le rôle du barreau, ou son rang de pourquoi. */
    static String rail(ClaimReport.Node node) {
        String fixe = RAILS.get(node.group());
        return fixe != null ? fixe : "Pourquoi " + node.depth();
    }

    /** La hauteur de toute une descente, mesurée avant d'être tracée. */
    static float ladderHeight(ClaimReport.Figure figure, PDType1Font font, float width) throws IOException {
        float total = 0f;
        for (int i = 0; i < figure.nodes().size(); i++) {
            total += rungHeight(rungLines(figure.nodes().get(i), font, width)) + (i == 0 ? 0f : RUNG_GAP);
        }
        return total;
    }

    /** La hauteur d'une figure, quelle que soit sa forme. */
    static float heightOf(ClaimReport.Figure figure, PDType1Font font, float margin, float contentWidth)
            throws IOException {
        if (figure.nodes().isEmpty()) {
            return 14f;
        }
        return figure.kind() == ClaimReport.FigureKind.FISHBONE
                ? layout(figure, font, margin, contentWidth).height() + 6f
                : ladderHeight(figure, font, contentWidth - 36f) + 6f;
    }

    // ---------- outils ----------

    /**
     * Replie un libellé sur une largeur EN POINTS, mesurée à la police.
     *
     * <p>Un mot plus large que la colonne est laissé entier et dépassera : le
     * tronquer perdrait l'information sans avertir.
     */
    static List<String> wrap(String value, PDType1Font font, float size, float width) throws IOException {
        List<String> lignes = new ArrayList<>();
        String reste = PdfBoxClaimReportRenderer.sanitize(value).strip();
        if (reste.isEmpty()) {
            lignes.add("");
            return lignes;
        }
        StringBuilder courante = new StringBuilder();
        for (String mot : reste.split("\\s+")) {
            String essai = courante.isEmpty() ? mot : courante + " " + mot;
            if (!courante.isEmpty() && font.getStringWidth(essai) / 1000 * size > width) {
                lignes.add(courante.toString());
                courante = new StringBuilder(mot);
            } else {
                courante = new StringBuilder(essai);
            }
        }
        lignes.add(courante.toString());
        return lignes;
    }

    private static String text(String s) {
        return s == null || s.isBlank() ? "—" : s;
    }

    /**
     * Les quelques gestes de tracé dont les figures ont besoin.
     *
     * <p>Une interface, et non des appels directs au flux : le moteur de mise en
     * page garde ses couleurs et son assainissement de texte en un seul endroit.
     */
    interface Pen {
        float[] INK = {0.102f, 0.102f, 0.180f};
        float[] MUTED = {0.45f, 0.45f, 0.50f};
        float[] INDIGO = {0.224f, 0.286f, 0.671f};
        float[] PANEL = {0.96f, 0.97f, 0.99f};

        void line(PDPageContentStream flux, float[] color, float x1, float y1, float x2, float y2, float w)
                throws IOException;

        void rect(PDPageContentStream flux, float[] color, float x, float y, float w, float h)
                throws IOException;

        void text(PDPageContentStream flux, PDType1Font font, float size, float[] color, float x, float y,
                  String s) throws IOException;
    }
}
