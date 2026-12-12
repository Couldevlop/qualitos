package com.openlab.qualitos.quality.dmaic.resolution.infrastructure;

import com.openlab.qualitos.quality.dmaic.resolution.application.ClaimReport;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le rapport client suit l'ordre que l'application lui donne : en-tête, puis
 * les étapes et leurs blocs. Une rubrique obligatoire vide se dit ; un long
 * texte passe à la page suivante ; un schéma se trace et ne se recopie pas.
 */
class PdfBoxClaimReportRendererTest {

    final PdfBoxClaimReportRenderer renderer = new PdfBoxClaimReportRenderer();

    static final ClaimReport.Figure ARETE = new ClaimReport.Figure(ClaimReport.FigureKind.FISHBONE,
            "Carters fissurés en sortie de presse",
            List.of(new ClaimReport.Node("Machines", "Outil usé", 1),
                    new ClaimReport.Node("Méthodes", "Instruction pas claire", 1),
                    new ClaimReport.Node("Machines", "Jeu de matrice", 1)));

    static final ClaimReport.Figure DESCENTE = new ClaimReport.Figure(ClaimReport.FigureKind.WHY_CHAIN,
            "Pourquoi le problème est-il survenu ?",
            List.of(new ClaimReport.Node("FACT", "Bavure en pied de carter", 1),
                    new ClaimReport.Node("WHY", "Outil usé", 1),
                    new ClaimReport.Node("ROOT", "Absence de compteur de coups", 2),
                    new ClaimReport.Node("ACTION", "Poser un compteur de coups", 3)));

    static ClaimReport rapport(String surveillance) {
        return new ClaimReport("Acme Industrie", "CL-2026-042", "Fissures carter", "Alice Martin",
                LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 20), "1 - Sévère",
                "V10 - Defect - Linear, cracks, tears, seams, broken, etc. and a much longer tail that is cut",
                List.of(
                        new ClaimReport.Step("D : Définir — étape 1", List.of(
                                new ClaimReport.Questions(List.of(
                                        new ClaimReport.Answer(
                                                "Quel est le problème et comment a-t-il été identifié ?",
                                                "Fissure à la base du carter"),
                                        new ClaimReport.Answer("Quelle est la quantité ?", null))))),
                        new ClaimReport.Step("M : Mesurer — étape 2", List.of(
                                new ClaimReport.Prose("Synthèse des mesures", "Tri à 100 % du stock"))),
                        new ClaimReport.Step("A : Analyser — étape 3", List.of(
                                new ClaimReport.Prose("Mesures conservatoires", "Isolement des lots"),
                                new ClaimReport.Actions("Actions de confinement", List.of(
                                        new ClaimReport.Action("Trier le stock suspect", "Endiguement",
                                                "Élevée", "Alice", "Clôturée", LocalDate.of(2026, 9, 25),
                                                LocalDate.of(2026, 9, 30), 100))),
                                new ClaimReport.Checks("Études rattachées", List.of("Gage R&R")),
                                new ClaimReport.Figures("Diagramme d'Ishikawa", List.of(ARETE)),
                                new ClaimReport.Figures("5 pourquoi", List.of(DESCENTE)))),
                        new ClaimReport.Step("I : Améliorer — étape 4", List.of(
                                new ClaimReport.Prose("Solutions retenues", "Nouvel outil"),
                                new ClaimReport.Actions("Plan d'actions (dossiers CAPA)", List.of(
                                        new ClaimReport.Action("Changer l'outil", "Corrective", "Moyenne",
                                                "Bob", "En cours", LocalDate.of(2026, 10, 5), null, 50))))),
                        new ClaimReport.Step("C : Contrôler — étape 5", List.of(
                                new ClaimReport.Questions(List.of(new ClaimReport.Answer(
                                        "Le plan de surveillance élimine-t-il la récurrence ?",
                                        surveillance)))))));
    }

    static String texte(byte[] pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc);
        }
    }

    @Test
    void lesCinqEtapesEtLEnTeteSontEcrits() throws IOException {
        String t = texte(renderer.render(rapport("Contrôle horaire")));

        assertThat(t).contains(PdfBoxClaimReportRenderer.TITLE, "Acme Industrie", "CL-2026-042",
                "Alice Martin", "01/10/2026", "20/10/2026", "1 - Sévère", "Fissure à la base du carter",
                "Tri à 100 % du stock", "Isolement des lots", "Nouvel outil", "Contrôle horaire",
                "étape 1", "étape 2", "étape 3", "étape 4", "étape 5",
                "Diagramme d'Ishikawa", "5 pourquoi", "Plan d'actions",
                "Le plan de surveillance élimine-t-il");
        // Une question sans réponse se dit, elle ne se tait pas.
        assertThat(t).contains(PdfBoxClaimReportRenderer.EMPTY);
        // Une case cochée sort en liste, pas en phrase.
        assertThat(t).contains("Études rattachées", "- Gage R&R");
    }

    /** Une étape dont toutes les questions ont été écartées s'écrit sans bloc, et sans « Non renseigné ». */
    @Test
    void uneEtapeSansBlocSEcritSansMentionDAbsence() throws IOException {
        ClaimReport r = new ClaimReport("Acme", "CL-1", "Carter", "Alice", null, null, null, null,
                List.of(new ClaimReport.Step("D : Définir — étape 1", List.of()),
                        new ClaimReport.Step("M : Mesurer — étape 2", List.of(
                                new ClaimReport.Prose("Synthèse des mesures", "Tri")))));

        String t = texte(renderer.render(r));

        assertThat(t).contains("étape 1", "étape 2", "Tri");
        assertThat(t).doesNotContain("Quel est");
    }

    /** Le titre est celui que le client nomme, et c'est aussi celui du document. */
    @Test
    void leTitreEstCeluiDuClient() throws IOException {
        byte[] pdf = renderer.render(rapport("x"));

        assertThat(texte(pdf)).contains("DMAIC report");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getDocumentInformation().getTitle()).isEqualTo("DMAIC report CL-2026-042");
        }
    }

    /**
     * La dernière colonne porte la DATE DE CLÔTURE, et non plus l'échéance :
     * sur un rapport qui se lit le problème traité, ce qu'un client vérifie,
     * c'est quand l'action a été close.
     */
    @Test
    void lesActionsSortentEnTableauAvecLeurDateDeCloture() throws IOException {
        String t = texte(renderer.render(rapport("Contrôle horaire")));

        assertThat(t).contains("Intitulé Nature Criticité Statut Responsable Date de clôture");
        assertThat(t).contains("Trier le stock suspect Endiguement Élevée Clôturée Alice 30/09/2026");
        // L'action en cours n'a pas de date de clôture : la case se lit « — ».
        assertThat(t).contains("Changer l'outil Corrective Moyenne En cours Bob —");
        // L'échéance a quitté le tableau : 25/09 et 05/10 n'y paraissent plus.
        assertThat(t).doesNotContain("25/09/2026", "05/10/2026");
    }

    /**
     * L'AVANCEMENT A QUITTÉ LES DEUX TABLEAUX d'actions — confinement et CAPA.
     *
     * <p>Le statut le dit déjà, et mieux : « Clôturée » et « 100 % » se
     * répètent, tandis que « En cours » et « 50 % » invitent un client à
     * discuter un chiffre d'avancement interne sur un document qui lui rend
     * compte d'un problème traité.
     *
     * <p>Le banc cherche l'EN-TÊTE et les deux pourcentages des actions, et non
     * « % » tout court : la synthèse des mesures du rapport dit « Tri à 100 %
     * du stock », et proscrire le signe ferait tomber un texte libre légitime.
     */
    @Test
    void lAvancementAQuitteLesTableauxDActions() throws IOException {
        String t = texte(renderer.render(rapport("Contrôle horaire")));

        assertThat(t).doesNotContain("Avanc.");
        assertThat(t).doesNotContain("Alice 30/09/2026 100 %", "Bob — 50 %");
        // Le texte libre garde son pourcentage : il n'est pas dans un tableau.
        assertThat(t).contains("Tri à 100 % du stock");
    }

    /**
     * L'Ishikawa et les 5 pourquoi sont TRACÉS. Le texte extrait porte donc les
     * étiquettes du schéma — catégories, rails de la descente — et non des
     * lignes « catégorie : libellé ».
     */
    @Test
    void lesSchemasSontTracesEtNonRecopiesEnTexte() throws IOException {
        String t = texte(renderer.render(rapport("Contrôle horaire")));

        assertThat(t).contains("Carters fissurés en sortie de presse", "Machines", "Méthodes",
                "Outil usé", "Instruction pas claire", "Jeu de matrice");
        assertThat(t).contains("Constat", "Bavure en pied de carter", "Pourquoi 1", "Cause racine",
                "Absence de compteur de coups", "Action", "Poser un compteur de coups");
        assertThat(t).doesNotContain("Machines : Outil usé");
    }

    /**
     * UNE SOUS-CAUSE EST DESSINÉE EN RETRAIT DE SA PARENTE.
     *
     * <p>C'est le défaut constaté en recette : la sous-cause était tracée au
     * même rang que la cause dont elle découle, et l'arête présentait donc une
     * réponse comme une piste indépendante. Sur un rapport client, c'est une
     * affirmation fausse sur l'analyse.
     *
     * <p>On MESURE, et on ne cherche pas le texte : les deux libellés sont
     * présents dans le flux du PDF dans les deux cas, défaut compris. C'est
     * l'abscisse de leur premier glyphe qui dit si la filiation est dessinée.
     */
    @Test
    void uneSousCauseEstDessineeEnRetraitDeSaParente() throws IOException {
        ClaimReport.Figure arete = new ClaimReport.Figure(ClaimReport.FigureKind.FISHBONE,
                "Carters fissurés en sortie de presse",
                List.of(new ClaimReport.Node("Machines", "Outil usé", 1),
                        new ClaimReport.Node("Machines", "Habilitation non vérifiée", 2)));

        byte[] pdf = renderer.render(new ClaimReport(null, null, "Projet", null, null, null, null,
                null, List.of(new ClaimReport.Step("A : Analyser — étape 3", List.of(
                        new ClaimReport.Figures("Diagramme d'Ishikawa", List.of(arete)))))));

        float parente = abscisseDe(pdf, "Outil");
        float sousCause = abscisseDe(pdf, "Habilitation");
        assertThat(sousCause)
                .as("la sous-cause s'écrit en retrait de sa parente")
                .isGreaterThan(parente);
    }

    /**
     * L'abscisse du premier glyphe du mot donné, cherché sur tout le document.
     *
     * <p>Le repli coupe une ligne en plusieurs morceaux : on vise donc un MOT
     * du libellé, pas le libellé entier, et on prend la ligne qui le porte.
     */
    static float abscisseDe(byte[] pdf, String mot) throws IOException {
        List<Float> trouvees = new ArrayList<>();
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PDFTextStripper arpenteur = new PDFTextStripper() {
                @Override
                protected void writeString(String texte, List<TextPosition> glyphes) {
                    if (texte.contains(mot) && !glyphes.isEmpty()) {
                        trouvees.add(glyphes.get(0).getXDirAdj());
                    }
                }
            };
            arpenteur.getText(doc);
        }
        assertThat(trouvees).as("le mot « %s » doit être écrit une fois", mot).hasSize(1);
        return trouvees.get(0);
    }

    /**
     * UNE FAMILLE SANS CAUSE GARDE SA BRANCHE ET SON ÉTIQUETTE.
     *
     * <p>L'arête ne montrait que les familles portant au moins une cause : un
     * diagramme 6M dont deux familles n'avaient rien se dessinait à quatre
     * branches. Le lecteur ne pouvait pas distinguer une famille EXPLORÉE SANS
     * RÉSULTAT d'une famille JAMAIS OUVERTE — deux affirmations différentes sur
     * l'analyse, et la seconde est la plus grave sur un rapport client.
     *
     * <p>Les branches sont donc DÉCLARÉES par la figure, et non déduites de ses
     * causes. Le banc n'en fournit qu'une seule, sur « Machines », et exige que
     * les six familles du 6M paraissent tout de même.
     */
    @Test
    void uneFamilleSansCauseGardeSaBranche() throws IOException {
        List<String> familles = List.of("Méthodes", "Main-d'œuvre", "Machines", "Matières",
                "Mesures", "Milieu");
        ClaimReport.Figure arete = new ClaimReport.Figure(ClaimReport.FigureKind.FISHBONE,
                "Carters fissurés en sortie de presse",
                List.of(new ClaimReport.Node("Machines", "Outil usé", 1)),
                familles);

        String t = texte(renderer.render(new ClaimReport(null, null, "Projet", null, null, null, null,
                null, List.of(new ClaimReport.Step("A : Analyser — étape 3", List.of(
                        new ClaimReport.Figures("Diagramme d'Ishikawa", List.of(arete))))))));

        assertThat(t).contains("Outil usé");
        // Les libellés sont comparés ASSAINIS, et non recopiés à la main : les
        // polices standard du PDF ne portent pas la ligature « œ », que le
        // rendu replie donc en « oe ». Recopier « Main-d'oeuvre » dans le banc
        // cacherait ce repli ; le mesurer avec la même fonction le dit.
        assertThat(t).as("les six familles du 6M paraissent, même sans cause")
                .contains(familles.stream().map(PdfBoxClaimReportRenderer::sanitize)
                        .toArray(String[]::new));
    }

    /** Un diagramme ouvert puis laissé vide se dit : une épine nue passerait pour un défaut de rendu. */
    @Test
    void unSchemaSansNoeudSeDit() throws IOException {
        ClaimReport vide = new ClaimReport(null, null, "Projet", null, null, null, null, null,
                List.of(new ClaimReport.Step("A : Analyser — étape 3", List.of(
                        new ClaimReport.Figures("Diagramme d'Ishikawa", List.of(
                                new ClaimReport.Figure(ClaimReport.FigureKind.FISHBONE, null, List.of())))))));

        assertThat(texte(renderer.render(vide))).contains("(sans énoncé)", "Ouvert, mais laissé vide.");
    }

    @Test
    void unLongTextePasseALaPageSuivante() throws IOException {
        String long_ = ("Une ligne de surveillance détaillée qui revient souvent. ").repeat(400);

        byte[] pdf = renderer.render(rapport(long_));

        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getNumberOfPages()).isGreaterThan(1);
        }
    }

    /** Une descente plus longue qu'une page se poursuit à la suivante, barreau entier. */
    @Test
    void uneLongueDescentePasseALaPageSuivante() throws IOException {
        List<ClaimReport.Node> barreaux = new ArrayList<>();
        for (int i = 1; i <= 40; i++) {
            barreaux.add(new ClaimReport.Node("WHY", ("Raison " + i + " détaillée ").repeat(4), i));
        }
        ClaimReport r = new ClaimReport(null, null, "Projet", null, null, null, null, null,
                List.of(new ClaimReport.Step("A : Analyser — étape 3", List.of(
                        new ClaimReport.Figures("5 pourquoi", List.of(new ClaimReport.Figure(
                                ClaimReport.FigureKind.WHY_CHAIN, "Longue descente", barreaux)))))));

        try (PDDocument doc = Loader.loadPDF(renderer.render(r))) {
            assertThat(doc.getNumberOfPages()).isGreaterThan(1);
            assertThat(new PDFTextStripper().getText(doc)).contains("Pourquoi 40");
        }
    }

    /**
     * UNE ARÊTE PLUS HAUTE QU'UNE PAGE NE PERD AUCUNE CAUSE.
     *
     * <p>Elle se trace d'un seul tenant : au-delà d'une page, elle débordait
     * par le bas et les branches du dessous disparaissaient, sans que rien ne
     * le signale. Elle se lit maintenant en plusieurs plaques, chacune sous le
     * même énoncé — et la DERNIÈRE cause est là.
     */
    @Test
    void uneAreteTropHautePasseEnPlusieursPlaques() throws IOException {
        List<ClaimReport.Node> causes = new ArrayList<>();
        for (String famille : List.of("Machines", "Méthodes", "Matières", "Milieu")) {
            for (int i = 1; i <= 10; i++) {
                causes.add(new ClaimReport.Node(famille,
                        "Cause " + i + " de " + famille + ", décrite en toutes lettres parce que "
                        + "c'est ainsi qu'on l'a relevée sur le terrain", 1));
            }
        }
        ClaimReport r = new ClaimReport("Acme", "CL-1", "Projet", null, null, null, null, null,
                List.of(new ClaimReport.Step("A : Analyser — étape 3", List.of(
                        new ClaimReport.Figures("Diagramme d'Ishikawa", List.of(
                                new ClaimReport.Figure(ClaimReport.FigureKind.FISHBONE,
                                        "Carters fissurés", causes)))))));

        try (PDDocument doc = Loader.loadPDF(renderer.render(r))) {
            String t = new PDFTextStripper().getText(doc);
            assertThat(doc.getNumberOfPages()).isGreaterThan(1);
            assertThat(t)
                    .as("la dernière cause de la dernière branche doit paraître")
                    .contains("Cause 10 de Milieu");
            // L'énoncé se répète : c'est le même diagramme, lu en deux fois.
            assertThat(t.split("Carters fissurés", -1).length - 1).isGreaterThan(2);
        }
    }

    /**
     * L'INTITULÉ RESTE AVEC SON SCHÉMA : une arête de plusieurs pages réservait
     * sa hauteur entière, et « Diagramme d'Ishikawa » partait seul sur une page
     * vide, loin de ce qu'il annonçait.
     */
    @Test
    void lIntituleNeResteJamaisSeulSurSaPage() throws IOException {
        List<ClaimReport.Node> causes = new ArrayList<>();
        for (int i = 1; i <= 24; i++) {
            causes.add(new ClaimReport.Node("Machines",
                    "Cause " + i + " de la presse, décrite en toutes lettres sur le terrain", 1));
        }
        ClaimReport r = new ClaimReport("Acme", "CL-1", "Projet", null, null, null, null, null,
                List.of(new ClaimReport.Step("A : Analyser — étape 3", List.of(
                        new ClaimReport.Figures("Diagramme d'Ishikawa", List.of(
                                new ClaimReport.Figure(ClaimReport.FigureKind.FISHBONE,
                                        "Carters fissurés", causes)))))));

        try (PDDocument doc = Loader.loadPDF(renderer.render(r))) {
            for (int p = 0; p < doc.getNumberOfPages(); p++) {
                PDFTextStripper lecteur = new PDFTextStripper();
                lecteur.setStartPage(p + 1);
                lecteur.setEndPage(p + 1);
                String page = lecteur.getText(doc);
                if (page.contains("Diagramme d'Ishikawa")) {
                    assertThat(page)
                            .as("l'intitulé annonce un schéma qui doit être sur la même page")
                            .contains("Carters fissurés", "Machines");
                }
            }
        }
    }

    /** Le NOM DU PROJET sort en entier : un rapport client ne nomme pas à moitié. */
    @Test
    void leNomDuProjetNeSAbregePas() throws IOException {
        String titre = "Pièces non fonctionnelles en sortie de ligne d'assemblage du site de Vernon";
        String t = texte(renderer.render(new ClaimReport("Acme", "CL-1", titre, null, null, null,
                null, null, List.of(new ClaimReport.Step("D : Définir — étape 1", List.of())))));

        assertThat(t).contains(titre);
    }

    @Test
    void unRapportViergeSortQuandMeme() throws IOException {
        String t = texte(renderer.render(new ClaimReport(null, null, "Projet", null, null, null, null, null,
                List.of(new ClaimReport.Step("D : Définir — étape 1", List.of(
                        new ClaimReport.Questions(List.of()),
                        new ClaimReport.Actions("Plan d'actions (dossiers CAPA)", List.of()),
                        new ClaimReport.Figures("Diagramme d'Ishikawa", List.of())))))));

        assertThat(t).contains("Projet", PdfBoxClaimReportRenderer.EMPTY);
    }

    /**
     * Une question longue se replie au lieu de sortir de la page.
     *
     * <p>On mesure, et on ne se contente pas de chercher le texte : un libellé
     * qui déborde est tout de même écrit dans le flux, le lire ne prouve donc
     * rien. C'est l'abscisse du dernier glyphe qui dit la vérité.
     */
    @Test
    void uneQuestionLongueNeSortPasDeLaPage() throws IOException {
        String question = "Les procédures ou leurs modifications ont-elles été documentées, "
                + "et les modifications correspondantes du système qualité ont-elles été "
                + "communiquées à l'ensemble des sites concernés par la fabrication ?";

        byte[] pdf = renderer.render(new ClaimReport("Acme", "CL-1", "Projet", null, null, null, null,
                null, List.of(new ClaimReport.Step("C : Contrôler — étape 5", List.of(
                        new ClaimReport.Questions(List.of(
                                new ClaimReport.Answer(question, "Oui"))))))));

        assertThat(texte(pdf)).contains("concernés par la fabrication ?");
        assertThat(borDroitMaximal(pdf))
                .isLessThanOrEqualTo(PdfBoxClaimReportRenderer.WIDTH - PdfBoxClaimReportRenderer.MARGIN);
    }

    /** L'abscisse droite du glyphe le plus avancé de tout le document. */
    static float borDroitMaximal(byte[] pdf) throws IOException {
        List<Float> bords = new ArrayList<>();
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PDFTextStripper arpenteur = new PDFTextStripper() {
                @Override
                protected void writeString(String texte, List<TextPosition> glyphes) {
                    for (TextPosition g : glyphes) {
                        bords.add(g.getXDirAdj() + g.getWidthDirAdj());
                    }
                }
            };
            arpenteur.getText(doc);
        }
        return bords.stream().reduce(0f, Float::max);
    }

    @Test
    void leTexteEstRameneAuJeuDesPolicesStandard() {
        assertThat(PdfBoxClaimReportRenderer.sanitize(null)).isEmpty();
        assertThat(PdfBoxClaimReportRenderer.sanitize("Été à Noël")).isEqualTo("Été à Noël");
        assertThat(PdfBoxClaimReportRenderer.sanitize("l’œuvre “x”\tfin")).isEqualTo("l'oeuvre \"x\" fin");
        assertThat(PdfBoxClaimReportRenderer.sanitize("a—b…")).isEqualTo("a—b…");
        assertThat(PdfBoxClaimReportRenderer.sanitize("Œ 漢")).isEqualTo("OE ?");
    }

    @Test
    void lesLignesSontCoupeesAuMot() {
        assertThat(PdfBoxClaimReportRenderer.wrap("  ")).containsExactly("");
        assertThat(PdfBoxClaimReportRenderer.wrap("court")).containsExactly("court");
        List<String> parts = PdfBoxClaimReportRenderer.wrap(("mot ").repeat(60));
        assertThat(parts).hasSizeGreaterThan(1).allSatisfy(p -> assertThat(p.length()).isLessThanOrEqualTo(100));
        assertThat(PdfBoxClaimReportRenderer.wrap("x".repeat(250))).hasSize(3);
    }
}
