package com.openlab.qualitos.quality.capa.recurrencemeasure.application;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Le cas d'usage sur ports simulés, sans Spring (§18.3 #7). */
class RecurrenceMeasureServiceTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID CAPA = UUID.randomUUID();
    private static final UUID ECART = UUID.randomUUID();
    private static final UUID RECIDIVE = UUID.randomUUID();
    private static final Instant CLOTURE = Instant.parse("2026-06-30T10:00:00Z");

    private CapasStub capas;
    private LiensStub liens;
    private ReponsesStub reponses;
    private PorteeStub portees;
    private RecurrenceMeasureService service;

    @BeforeEach
    void setUp() {
        capas = new CapasStub();
        liens = new LiensStub();
        reponses = new ReponsesStub();
        portees = new PorteeStub();
        service = new RecurrenceMeasureService(capas, liens, reponses, () -> TENANT, portees);
    }

    private void unDossier(Instant clotureLe) {
        capas.dossiers = List.of(new VerifiedCapaPort.VerifiedCapa(CAPA,
                "Reprise de l'outil de finition", "CLOSED", clotureLe,
                ECART, "Ext-NC-2026-0003", "Cote hors tolerance"));
    }

    private void uneRecidive(LocalDate fabriqueLe) {
        liens.recidives = List.of(new CapaRecurrenceLinkPort.RecurrentNc(ECART, RECIDIVE,
                "Ext-NC-2026-0019", "La meme cote, en septembre", fabriqueLe));
    }

    @Test
    @DisplayName("LA PORTÉE DU LECTEUR descend jusqu'aux deux requêtes")
    void laPorteeDescendJusquAuxRequetes() {
        UUID lecteur = UUID.randomUUID();
        portees.portee = ReaderScope.onlyReportedBy(lecteur);
        unDossier(CLOTURE);
        uneRecidive(LocalDate.of(2026, 9, 2));

        service.measure();

        // Un filtre pose en memoire apres coup laisserait la base rendre les
        // lignes, et la restriction ne serait qu'un rideau (ADR 0081).
        assertThat(capas.porteeRecue).isEqualTo(portees.portee);
        assertThat(liens.porteeRecue).isEqualTo(portees.portee);
    }

    @Test
    @DisplayName("hors portée vaut INTROUVABLE, et non « interdit »")
    void horsPorteeVautIntrouvable() {
        portees.portee = ReaderScope.onlyReportedBy(UUID.randomUUID());
        // Le port, restreint, ne rend rien a ce lecteur.
        capas.dossiers = List.of();

        // Un refus distinct revelerait l'existence du dossier.
        assertThatThrownBy(() -> service.confirm(CAPA, false, null))
                .isInstanceOf(RecurrenceMeasureNotFoundException.class);
        assertThat(reponses.ecrites).isEmpty();
    }

    @Test
    @DisplayName("un dossier encore en cours PARAÎT, mais sa réponse ne s'enregistre pas")
    void dossierEnCours() {
        capas.dossiers = List.of(new VerifiedCapaPort.VerifiedCapa(CAPA,
                "Jugee efficace, dossier ouvert", "IN_PROGRESS", null,
                ECART, "Ext-NC-2026-0011", "Cote hors tolerance"));
        uneRecidive(LocalDate.of(2026, 9, 2));

        RecurrenceMeasureDto.Row ligne = service.measure().rows().get(0);

        // La specification demande TOUS LES STATUTS dans le tableau ; la fenetre
        // des evaluations, elle, n'accepte le verdict que sur un dossier resolu
        // ou clos. Les deux tiennent si la ligne parait en disant que la
        // reponse ne peut pas encore etre posee.
        assertThat(ligne.recordable()).isFalse();
        assertThat(ligne.answerableYes()).isFalse();
        assertThat(ligne.answerableNo()).isFalse();

        assertThatThrownBy(() -> service.confirm(CAPA, false, null))
                .isInstanceOf(RecurrenceMeasureValidationException.class)
                .hasMessageContaining("resolu ou clos");
        assertThat(reponses.ecrites)
                .as("laisser la fenetre des evaluations refuser rendrait une erreur de serveur")
                .isEmpty();
    }

    @Test
    @DisplayName("un dossier résolu accepte la réponse")
    void dossierResolu() {
        capas.dossiers = List.of(new VerifiedCapaPort.VerifiedCapa(CAPA,
                "Reprise de l'outil", "RESOLVED", CLOTURE,
                ECART, "Ext-NC-2026-0012", "Cote hors tolerance"));

        assertThat(service.measure().rows().get(0).recordable()).isTrue();
        service.confirm(CAPA, true, null);
        assertThat(reponses.ecrites).containsExactly(CAPA);
    }

    @Test
    @DisplayName("l'écart d'origine et son titre accompagnent la CAPA")
    void lEcartDOrigineEstNomme() {
        unDossier(CLOTURE);
        uneRecidive(LocalDate.of(2026, 9, 2));

        RecurrenceMeasureDto.Row ligne = service.measure().rows().get(0);

        assertThat(ligne.sourceNcReference()).isEqualTo("Ext-NC-2026-0003");
        assertThat(ligne.sourceNcTitle()).isEqualTo("Cote hors tolerance");
        assertThat(ligne.recurrences()).extracting(RecurrenceMeasureDto.RecurrentRow::reference)
                .containsExactly("Ext-NC-2026-0019");
    }

    @Test
    @DisplayName("les récidives reçues du même type comptent l'écart courant")
    void leCompteInclutLEcartCourant() {
        unDossier(CLOTURE);
        uneRecidive(LocalDate.of(2026, 9, 2));

        // « les NC cochees + la NC actuelle » : le compte vaut deux quand le
        // probleme est revenu une fois.
        assertThat(service.measure().rows().get(0).recurrenceCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("sans récidive, le compte est zéro et les deux réponses sont ouvertes")
    void sansRecidive() {
        unDossier(CLOTURE);

        RecurrenceMeasureDto.Row ligne = service.measure().rows().get(0);

        assertThat(ligne.recurrenceCount()).isZero();
        assertThat(ligne.answerableYes()).isTrue();
        assertThat(ligne.answerableNo()).isTrue();
    }

    @Test
    @DisplayName("une récidive née après la clôture ne laisse cocher que « non »")
    void apresLaCloture() {
        unDossier(CLOTURE);
        uneRecidive(LocalDate.of(2026, 9, 2));

        RecurrenceMeasureDto.Row ligne = service.measure().rows().get(0);

        assertThat(ligne.recurrenceAfterClosure()).isTrue();
        assertThat(ligne.answerableYes()).isFalse();
        assertThat(ligne.answerableNo()).isTrue();
        assertThat(service.measure().withRecurrenceAfterClosure()).isEqualTo(1);
    }

    @Test
    @DisplayName("une récidive née avant la clôture ne laisse cocher que « oui »")
    void avantLaCloture() {
        unDossier(CLOTURE);
        uneRecidive(LocalDate.of(2026, 3, 17));

        RecurrenceMeasureDto.Row ligne = service.measure().rows().get(0);

        assertThat(ligne.recurrenceBeforeClosure()).isTrue();
        assertThat(ligne.answerableYes()).isTrue();
        assertThat(ligne.answerableNo()).isFalse();
    }

    @Test
    @DisplayName("confirmer « oui » malgré une récidive postérieure est REFUSÉ")
    void confirmationRefusee() {
        unDossier(CLOTURE);
        uneRecidive(LocalDate.of(2026, 9, 2));

        // L'ecran grise la case, mais l'API reste ouverte : la regle est au
        // domaine, pas a l'affichage.
        assertThatThrownBy(() -> service.confirm(CAPA, true, "Deux pieces en septembre"))
                .isInstanceOf(RecurrenceMeasureValidationException.class)
                .hasMessageContaining("APRES");
        assertThat(reponses.ecrites).isEmpty();
    }

    @Test
    @DisplayName("prononcer « non » sur des récidives antérieures est REFUSÉ")
    void inefficaciteRefusee() {
        unDossier(CLOTURE);
        uneRecidive(LocalDate.of(2026, 3, 17));

        assertThatThrownBy(() -> service.confirm(CAPA, false, null))
                .isInstanceOf(RecurrenceMeasureValidationException.class)
                .hasMessageContaining("AVANT");
        assertThat(reponses.ecrites).isEmpty();
    }

    @Test
    @DisplayName("la réponse recevable est écrite par le chemin des évaluations")
    void reponseEcrite() {
        unDossier(CLOTURE);
        uneRecidive(LocalDate.of(2026, 9, 2));

        service.confirm(CAPA, false, "Deux pieces en septembre");

        assertThat(reponses.ecrites).containsExactly(CAPA);
        assertThat(reponses.dernierVerdict).isFalse();
        assertThat(reponses.dernierConstat).isEqualTo("Deux pieces en septembre");
    }

    @Test
    @DisplayName("un dossier hors périmètre n'est pas jugé ici")
    void horsPerimetre() {
        unDossier(CLOTURE);

        assertThatThrownBy(() -> service.confirm(UUID.randomUUID(), false, null))
                .isInstanceOf(RecurrenceMeasureNotFoundException.class);
        assertThat(reponses.ecrites).isEmpty();
    }

    @Test
    @DisplayName("un dossier sans écart d'origine n'interroge pas la table de liens")
    void sansEcartDOrigine() {
        capas.dossiers = List.of(new VerifiedCapaPort.VerifiedCapa(CAPA,
                "Action nee d'un audit", "IN_PROGRESS", CLOTURE, null, null, null));

        RecurrenceMeasureDto.Row ligne = service.measure().rows().get(0);

        assertThat(liens.appels)
                .as("interroger la base sans ecart d'origine est un cout pour rien")
                .isZero();
        assertThat(ligne.recurrenceCount()).isZero();
    }

    // --- Doublures --------------------------------------------------------

    private static final class CapasStub implements VerifiedCapaPort {
        List<VerifiedCapa> dossiers = List.of();
        ReaderScope porteeRecue;

        @Override
        public List<VerifiedCapa> findAnsweredEffective(UUID tenantId, ReaderScope scope) {
            porteeRecue = scope;
            return dossiers;
        }
    }

    private static final class LiensStub implements CapaRecurrenceLinkPort {
        List<RecurrentNc> recidives = List.of();
        ReaderScope porteeRecue;
        int appels;

        @Override
        public List<RecurrentNc> recurrencesOf(UUID tenantId, Collection<UUID> sourceNcIds,
                                               ReaderScope scope) {
            appels++;
            porteeRecue = scope;
            return recidives;
        }
    }

    private static final class PorteeStub implements MeasureScopeProvider {
        ReaderScope portee = ReaderScope.all();

        @Override
        public ReaderScope current() {
            return portee;
        }
    }

    private static final class ReponsesStub implements EffectivenessAnswerPort {
        final List<UUID> ecrites = new ArrayList<>();
        Boolean dernierVerdict;
        String dernierConstat;

        @Override
        public void answer(UUID capaId, boolean effective, String observed) {
            ecrites.add(capaId);
            dernierVerdict = effective;
            dernierConstat = observed;
        }
    }
}
