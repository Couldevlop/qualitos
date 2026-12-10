package com.openlab.qualitos.quality.dmaic.resolution.infrastructure;

import com.openlab.qualitos.quality.dmaic.resolution.application.ClaimReport;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le découpage d'une arête en plaques, et le retrait des sous-causes.
 *
 * <p>Une arête n'a pas de ligne où se couper : au-delà d'une page, elle est
 * débitée en plaques qui portent chacune le même énoncé. Depuis que les
 * sous-causes y sont dessinées en retrait, la coupure ne peut plus tomber
 * n'importe où — une plaque qui commencerait par une sous-cause montrerait un
 * rang 2 en retrait sous rien, son amorce partant d'une colonne vide.
 */
class ClaimReportFiguresTest {

    static final PDType1Font REGULAR = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    static final float MARGIN = 48f;
    static final float CONTENT_W = 595.27563f - 2 * MARGIN;

    /**
     * Six descentes réparties sur deux branches : chaque cause de premier
     * niveau porte deux sous-causes, dans l'ordre que le rapport attend.
     */
    static ClaimReport.Figure arete() {
        List<ClaimReport.Node> noeuds = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            String famille = i % 2 == 0 ? "Machines" : "Méthodes";
            noeuds.add(new ClaimReport.Node(famille, "Cause de premier niveau " + i, 1));
            noeuds.add(new ClaimReport.Node(famille, "Sous-cause " + i + "a", 2));
            noeuds.add(new ClaimReport.Node(famille, "Sous-cause " + i + "b", 2));
        }
        return new ClaimReport.Figure(ClaimReport.FigureKind.FISHBONE, "Carters fissurés", noeuds);
    }

    /**
     * AUCUNE PLAQUE NE COMMENCE PAR UNE SOUS-CAUSE, et rien n'est perdu.
     *
     * <p>Le banc balaie les hauteurs disponibles plutôt que d'en fixer une : la
     * hauteur à laquelle la coupure tombe au mauvais endroit dépend du repli,
     * donc de la police et de la largeur des colonnes. Viser une seule valeur
     * reviendrait à parier sur l'endroit du défaut — et c'est précisément ce
     * qu'on ne sait pas d'avance.
     *
     * <p>Les hauteurs balayées laissent toutes la place à une descente entière ;
     * le cas où une seule descente ne tient pas dans une plaque est vérifié à
     * part, parce que la règle y cède, à dessein.
     */
    @Test
    void aucunePlaqueNeCommenceParUneSousCause() throws IOException {
        ClaimReport.Figure arete = arete();

        for (float hauteur = 120f; hauteur <= 420f; hauteur += 10f) {
            List<ClaimReport.Figure> plaques =
                    ClaimReportFigures.plates(arete, REGULAR, MARGIN, CONTENT_W, hauteur);

            assertThat(plaques).as("une plaque au moins, à la hauteur %s", hauteur).isNotEmpty();
            for (ClaimReport.Figure plaque : plaques) {
                assertThat(plaque.nodes()).as("une plaque vide à la hauteur %s", hauteur).isNotEmpty();
                assertThat(plaque.nodes().get(0).depth())
                        .as("la plaque « %s » commence par une sous-cause, à la hauteur %s",
                                plaque.nodes().get(0).label(), hauteur)
                        .isEqualTo(1);
            }
            assertThat(toutesLesCauses(plaques))
                    .as("l'ordre et le compte des causes à la hauteur %s", hauteur)
                    .isEqualTo(arete.nodes());
        }
    }

    /**
     * UNE DESCENTE QUI NE TIENT NULLE PART SE COUPE TOUT DE MÊME.
     *
     * <p>La règle cède ici, et c'est l'arbitrage : perdre une cause d'un rapport
     * client serait pire que la montrer sans sa parente. Personne ne verrait la
     * perte, et le rapport engage l'entreprise.
     */
    @Test
    void uneDescenteQuiNeTientNullePartSeCoupeToutDeMeme() throws IOException {
        ClaimReport.Figure arete = arete();

        List<ClaimReport.Figure> plaques =
                ClaimReportFigures.plates(arete, REGULAR, MARGIN, CONTENT_W, 1f);

        assertThat(toutesLesCauses(plaques)).isEqualTo(arete.nodes());
    }

    /**
     * LE RETRAIT CROÎT AVEC LE RANG, PUIS S'ARRÊTE.
     *
     * <p>Le plafond n'est pas un détail d'esthétique : la colonne d'écriture
     * d'une arête chargée descend à 38 points, et un retrait non borné
     * pousserait le dernier rang d'une descente profonde contre la pointe de la
     * branche voisine. Passé le plafond, les rangs se distinguent encore par
     * leur amorce.
     */
    @Test
    void leRetraitCroitAvecLeRangPuisSArrete() {
        float colonne = 38f;

        assertThat(ClaimReportFigures.retrait(1, colonne)).isZero();
        assertThat(ClaimReportFigures.retrait(2, colonne))
                .isEqualTo(ClaimReportFigures.INDENT);
        assertThat(ClaimReportFigures.retrait(3, colonne))
                .isGreaterThan(ClaimReportFigures.retrait(2, colonne));
        // Le plafond : un rang 9 ne se retire pas plus qu'un rang 8.
        assertThat(ClaimReportFigures.retrait(9, colonne))
                .isEqualTo(colonne * ClaimReportFigures.INDENT_MAX)
                .isEqualTo(ClaimReportFigures.retrait(8, colonne));
        // Un rang absurde ne retire pas non plus vers la gauche.
        assertThat(ClaimReportFigures.retrait(0, colonne)).isZero();
    }

    /** Les causes de toutes les plaques, bout à bout, dans l'ordre des plaques. */
    static List<ClaimReport.Node> toutesLesCauses(List<ClaimReport.Figure> plaques) {
        List<ClaimReport.Node> toutes = new ArrayList<>();
        for (ClaimReport.Figure plaque : plaques) {
            toutes.addAll(plaque.nodes());
        }
        return toutes;
    }
}
