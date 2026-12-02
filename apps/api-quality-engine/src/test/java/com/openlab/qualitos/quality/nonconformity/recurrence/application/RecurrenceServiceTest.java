package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ProductionReference;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.RecurrenceDeclaration;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.RecurrenceLink;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.RecurrenceLinkRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Le service d'orchestration, sur ports simules : aucun contexte Spring, aucune
 * base (CLAUDE.md §18.3 #7).
 */
class RecurrenceServiceTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID NC = UUID.randomUUID();
    private static final UUID PRECEDENT = UUID.randomUUID();
    private static final UUID PRODUIT = UUID.randomUUID();
    private static final LocalDate FABRIQUE_LE = LocalDate.of(2026, 3, 12);
    private static final UUID DECLARANT = UUID.randomUUID();
    private static final Instant MAINTENANT = Instant.parse("2026-12-02T10:15:30Z");

    private SimilarNcPort similaires;
    private RecurrenceLinkRepository liens;
    private NcManufacturingPort fabrication;
    private RecurrenceService service;

    @BeforeEach
    void setUp() {
        similaires = mock(SimilarNcPort.class);
        liens = mock(RecurrenceLinkRepository.class);
        fabrication = mock(NcManufacturingPort.class);
        // Par defaut, les ecarts vises existent et sont visibles du client :
        // chaque banc qui veut l'inverse le dit explicitement.
        when(similaires.existingExternalIds(org.mockito.ArgumentMatchers.eq(TENANT), any()))
                .thenAnswer(appel -> appel.getArgument(1));
        service = new RecurrenceService(similaires, liens, fabrication,
                () -> TENANT, () -> DECLARANT,
                Clock.fixed(MAINTENANT, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("tant que les trois criteres ne sont pas la, aucune recherche n'est lancee")
    void criteresIncomplets_aucuneRecherche() {
        assertThat(service.findSimilar("PRODUCT", "SURFACE_DEFECT", null, null)).isEmpty();
        assertThat(service.findSimilar(null, "SURFACE_DEFECT", PRODUIT, null)).isEmpty();
        assertThat(service.findSimilar("PRODUCT", null, PRODUIT, null)).isEmpty();

        verifyNoInteractions(similaires);
    }

    @Test
    @DisplayName("les trois criteres reunis interrogent le port, pour le client courant")
    void criteresComplets_interrogeLePort() {
        SimilarNcPort.SimilarNc trouve = new SimilarNcPort.SimilarNc(
                PRECEDENT, "Ext-NC-2026-0021", "Micro-rayures sur capot", "MINOR", "Capot");
        when(similaires.findSimilar(eq(TENANT), any(), isNull(), eq(RecurrenceService.MAX_SIMILAR)))
                .thenReturn(List.of(trouve));

        List<SimilarNcPort.SimilarNc> resultat =
                service.findSimilar("PRODUCT", "SURFACE_DEFECT", PRODUIT, null);

        assertThat(resultat).containsExactly(trouve);
    }

    @Test
    @DisplayName("un ecart deja cree ne se propose pas a lui-meme")
    void unEcartNeSeProposePasALuiMeme() {
        service.findSimilar("PRODUCT", "SURFACE_DEFECT", PRODUIT, NC);

        verify(similaires).findSimilar(eq(TENANT), any(), eq(NC), eq(RecurrenceService.MAX_SIMILAR));
    }

    @Test
    @DisplayName("une declaration vide n'ecrit rien : pas de lien, pas d'ecriture sur la fiche")
    void declarationVide_nEcritRien() {
        service.declare(NC, RecurrenceDeclaration.none());

        verifyNoInteractions(liens);
        verifyNoInteractions(fabrication);
    }

    @Test
    @DisplayName("une date seule, sans lien, s'ecrit quand meme sur la fiche")
    void dateSeule_sEcritSurLaFiche() {
        service.declare(NC, RecurrenceDeclaration.of(List.of(), FABRIQUE_LE, null));

        verify(fabrication).applyManufacturing(TENANT, NC, FABRIQUE_LE, null);
        verifyNoInteractions(liens);
    }

    @Test
    @DisplayName("une recidive declaree pose ses liens, datee et signee du declarant")
    void recidiveDeclaree_poseSesLiens() {
        ProductionReference lot = ProductionReference.batch("L2026-1187");

        service.declare(NC, RecurrenceDeclaration.of(List.of(PRECEDENT), FABRIQUE_LE, lot));

        verify(fabrication).applyManufacturing(TENANT, NC, FABRIQUE_LE, lot);
        verify(liens).saveNew(eq(TENANT), org.mockito.ArgumentMatchers.argThat(poses -> {
            assertThat(poses).hasSize(1);
            RecurrenceLink l = poses.get(0);
            assertThat(l.ncId()).isEqualTo(NC);
            assertThat(l.previousNcId()).isEqualTo(PRECEDENT);
            assertThat(l.declaredBy()).isEqualTo(DECLARANT);
            assertThat(l.declaredAt()).isEqualTo(MAINTENANT);
            return true;
        }));
    }

    @Test
    @DisplayName("plusieurs ecarts coches posent plusieurs liens en une fois")
    void plusieursEcartsCoches_posentPlusieursLiens() {
        UUID second = UUID.randomUUID();

        service.declare(NC, RecurrenceDeclaration.of(List.of(PRECEDENT, second), FABRIQUE_LE, null));

        verify(liens, times(1)).saveNew(eq(TENANT), org.mockito.ArgumentMatchers.argThat(
                poses -> poses.size() == 2));
    }

    @Test
    @DisplayName("se declarer sa propre recidive est refuse, meme hors de l'ecran")
    void sePropreRecidive_estRefusee() {
        assertThatThrownBy(() -> service.declare(NC,
                RecurrenceDeclaration.of(List.of(NC), FABRIQUE_LE, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sa propre recidive");

        verify(liens, never()).saveNew(any(), any());
    }

    @Test
    @DisplayName("les ecarts que celui-ci repete se relisent sur sa fiche")
    void lesEcartsRepetesSeRelisent() {
        RecurrenceLink pose = new RecurrenceLink(UUID.randomUUID(), NC, PRECEDENT, DECLARANT, MAINTENANT);
        when(liens.findDeclaredBy(TENANT, NC)).thenReturn(List.of(pose));

        assertThat(service.declaredBy(NC)).containsExactly(pose);
    }

    @Test
    @DisplayName("un ecart anterieur hors du perimetre du client est refuse, et rien n'est pose")
    void unEcartHorsDuClient_estRefuse() {
        // Le port ne le rend pas : il appartient a un autre client, ou n'existe
        // pas. Les deux cas se traitent pareil -- on ne dit pas lequel.
        when(similaires.existingExternalIds(TENANT, List.of(PRECEDENT))).thenReturn(List.of());

        assertThatThrownBy(() -> service.declare(NC,
                RecurrenceDeclaration.of(List.of(PRECEDENT), FABRIQUE_LE, null)))
                .isInstanceOf(com.openlab.qualitos.quality.nonconformity.recurrence.domain
                        .RecurrenceDeclarationException.class);

        verify(liens, never()).saveNew(any(), any());
        // LA DATE NON PLUS ne s'ecrit pas : la verification precede toute
        // ecriture, sinon un appel refuse laisserait une trace sur la fiche.
        verifyNoInteractions(fabrication);
    }

    @Test
    @DisplayName("un seul ecart invisible parmi plusieurs suffit a tout refuser")
    void unSeulEcartInvisibleRefuseTout() {
        UUID second = UUID.randomUUID();
        when(similaires.existingExternalIds(TENANT, List.of(PRECEDENT, second)))
                .thenReturn(List.of(PRECEDENT));

        assertThatThrownBy(() -> service.declare(NC,
                RecurrenceDeclaration.of(List.of(PRECEDENT, second), FABRIQUE_LE, null)))
                .isInstanceOf(com.openlab.qualitos.quality.nonconformity.recurrence.domain
                        .RecurrenceDeclarationException.class);

        verify(liens, never()).saveNew(any(), any());
    }

    @Test
    @DisplayName("sans lien a poser, aucune verification n'est demandee")
    void sansLien_aucuneVerification() {
        service.declare(NC, RecurrenceDeclaration.of(List.of(), FABRIQUE_LE, null));

        verify(similaires, never()).existingExternalIds(any(), any());
    }
}
