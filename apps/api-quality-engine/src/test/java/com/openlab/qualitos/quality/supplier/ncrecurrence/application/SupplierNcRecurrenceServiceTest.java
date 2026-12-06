package com.openlab.qualitos.quality.supplier.ncrecurrence.application;

import com.openlab.qualitos.quality.supplier.ncrecurrence.domain.SimilarSupplierNc;
import com.openlab.qualitos.quality.supplier.ncrecurrence.domain.SupplierNcRecurrenceDeclaration;
import com.openlab.qualitos.quality.supplier.ncrecurrence.domain.SupplierRecurrenceLookup;
import com.openlab.qualitos.quality.supplier.ncrecurrence.domain.SupplierSimilarNcRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Le cas d'usage se teste sans Spring, sur des ports simulés (§18.3 #7). */
class SupplierNcRecurrenceServiceTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID FOURNISSEUR = UUID.randomUUID();
    private static final UUID AUTRE_FOURNISSEUR = UUID.randomUUID();
    private static final UUID ECART = UUID.randomUUID();
    private static final UUID ANCIEN = UUID.randomUUID();
    private static final UUID AUTRE_ANCIEN = UUID.randomUUID();
    private static final Instant MAINTENANT = Instant.parse("2026-12-06T10:15:30Z");

    private SimilaireStub similaires;
    private LiensStub liens;
    private SupplierNcRecurrenceService service;

    @BeforeEach
    void setUp() {
        similaires = new SimilaireStub();
        liens = new LiensStub();
        service = new SupplierNcRecurrenceService(similaires, liens,
                () -> TENANT,
                new SupplierRecurrenceActorProvider() {
                    @Override public UUID currentUserId() { return null; }
                    @Override public String currentUserName() { return "Ahmed El Mouatassim"; }
                },
                Clock.fixed(MAINTENANT, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("un classement incomplet ne cherche rien, et n'appelle pas la base")
    void classementIncomplet() {
        assertThat(service.findSimilar(null, "PRODUCT", "PRD-DIM", "PN-7", null)).isEmpty();
        assertThat(service.findSimilar(FOURNISSEUR, null, "PRD-DIM", "PN-7", null)).isEmpty();
        assertThat(service.findSimilar(FOURNISSEUR, "PRODUCT", null, "PN-7", null)).isEmpty();
        assertThat(service.findSimilar(FOURNISSEUR, "PRODUCT", "PRD-DIM", null, null)).isEmpty();

        assertThat(similaires.appels)
                .as("interroger la base sur un classement incomplet est un cout pour rien")
                .isZero();
    }

    @Test
    @DisplayName("les quatre posés, les écarts antérieurs du fournisseur sont rendus")
    void classementComplet() {
        similaires.reponse = List.of(new SimilarSupplierNc(ANCIEN, "Sup-NC-2026-0003",
                "Jeu au montage", "MAJOR", "OPEN", LocalDate.of(2026, 3, 17)));

        List<SupplierNcRecurrenceDto.SimilarRow> lignes =
                service.findSimilar(FOURNISSEUR, "PRODUCT", "PRD-DIM", "PN-7", ECART);

        assertThat(lignes).hasSize(1);
        assertThat(lignes.get(0).reference()).isEqualTo("Sup-NC-2026-0003");
        assertThat(lignes.get(0).description())
                .as("le descriptif est ce qui permet de reconnaitre sans ouvrir la fiche")
                .isEqualTo("Jeu au montage");
        assertThat(similaires.dernierTenant).isEqualTo(TENANT);
        assertThat(similaires.dernierExclu).isEqualTo(ECART);
        assertThat(similaires.derniereLimite).isEqualTo(SupplierNcRecurrenceService.MAX_PROPOSED);
        assertThat(similaires.dernierLookup.supplierId()).isEqualTo(FOURNISSEUR);
    }

    @Test
    @DisplayName("sans récidive reconnue, rien n'est écrit")
    void rienSansRecidive() {
        service.declare(FOURNISSEUR, ECART, SupplierNcRecurrenceDeclaration.NONE);

        assertThat(liens.poses).isEmpty();
    }

    @Test
    @DisplayName("l'écart qui recommence porte un identifiant")
    void ecartCourantExige() {
        assertThatThrownBy(() ->
                service.declare(FOURNISSEUR, null, SupplierNcRecurrenceDeclaration.NONE))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("un écart ne peut pas être la reprise de lui-même")
    void pasDeLienSurSoiMeme() {
        SupplierNcRecurrenceDeclaration d = new SupplierNcRecurrenceDeclaration(List.of(ECART));

        assertThatThrownBy(() -> service.declare(FOURNISSEUR, ECART, d))
                .isInstanceOf(SupplierNcRecurrenceValidationException.class)
                .hasMessageContaining("lui-meme");
        assertThat(liens.poses).isEmpty();
    }

    @Test
    @DisplayName("un écart antérieur introuvable chez CE fournisseur est refusé, pas ignoré")
    void ancienInconnuRefuse() {
        liens.connus = List.of(ANCIEN);
        SupplierNcRecurrenceDeclaration d =
                new SupplierNcRecurrenceDeclaration(List.of(ANCIEN, AUTRE_ANCIEN));

        assertThatThrownBy(() -> service.declare(FOURNISSEUR, ECART, d))
                .as("l'ignorer laisserait croire que la recidive a ete enregistree")
                .isInstanceOf(SupplierNcRecurrenceValidationException.class)
                .hasMessageContaining("introuvable");
        assertThat(liens.poses).isEmpty();
    }

    @Test
    @DisplayName("le fournisseur entre dans la question : l'écart d'un autre n'est pas candidat")
    void leFournisseurEstDansLaQuestion() {
        liens.connus = List.of(ANCIEN);
        liens.seulementPour = AUTRE_FOURNISSEUR;
        SupplierNcRecurrenceDeclaration d = new SupplierNcRecurrenceDeclaration(List.of(ANCIEN));

        assertThatThrownBy(() -> service.declare(FOURNISSEUR, ECART, d))
                .as("un lien vers l'ecart d'un autre fournisseur degraderait sa note sans cause")
                .isInstanceOf(SupplierNcRecurrenceValidationException.class);
    }

    @Test
    @DisplayName("les écarts reconnus sont liés, avec qui l'a déclaré et quand")
    void liensPoses() {
        liens.connus = List.of(ANCIEN, AUTRE_ANCIEN);

        service.declare(FOURNISSEUR, ECART,
                new SupplierNcRecurrenceDeclaration(List.of(ANCIEN, AUTRE_ANCIEN)));

        assertThat(liens.poses).containsExactly(ANCIEN, AUTRE_ANCIEN);
        assertThat(liens.dernierTenant).isEqualTo(TENANT);
        assertThat(liens.dernierNc).isEqualTo(ECART);
        assertThat(liens.dernierInstant).isEqualTo(MAINTENANT);
        assertThat(liens.dernierNom)
                .as("un rapprochement se justifie devant un auditeur")
                .isEqualTo("Ahmed El Mouatassim");
    }

    @Test
    @DisplayName("les deux sens du lien se relisent")
    void relectureDesDeuxSens() {
        liens.precedents = List.of(ANCIEN);
        liens.reprises = List.of(ECART);

        assertThat(service.previousOf(ECART)).containsExactly(ANCIEN);
        assertThat(service.recurrencesOf(ANCIEN)).containsExactly(ECART);
    }

    // --- Doublures --------------------------------------------------------

    private static final class SimilaireStub implements SupplierSimilarNcRepository {
        int appels;
        UUID dernierTenant;
        UUID dernierExclu;
        int derniereLimite;
        SupplierRecurrenceLookup dernierLookup;
        List<SimilarSupplierNc> reponse = List.of();

        @Override
        public List<SimilarSupplierNc> findSimilar(UUID tenantId, SupplierRecurrenceLookup lookup,
                                                   UUID excluded, int limit) {
            appels++;
            dernierTenant = tenantId;
            dernierLookup = lookup;
            dernierExclu = excluded;
            derniereLimite = limit;
            return reponse;
        }
    }

    private static final class LiensStub implements SupplierNcRecurrenceLinkPort {
        final List<UUID> poses = new ArrayList<>();
        List<UUID> connus = List.of();
        List<UUID> precedents = List.of();
        List<UUID> reprises = List.of();
        /** Les ecarts connus n'appartiennent qu'a ce fournisseur-la. */
        UUID seulementPour;
        UUID dernierTenant;
        UUID dernierNc;
        Instant dernierInstant;
        String dernierNom;

        @Override
        public void link(UUID tenantId, UUID ncId, List<UUID> previousNcIds,
                         Instant declaredAt, UUID declaredById, String declaredByName) {
            dernierTenant = tenantId;
            dernierNc = ncId;
            dernierInstant = declaredAt;
            dernierNom = declaredByName;
            poses.addAll(previousNcIds);
        }

        @Override
        public List<UUID> previousOf(UUID tenantId, UUID ncId) {
            dernierTenant = tenantId;
            return precedents;
        }

        @Override
        public List<UUID> recurrencesOf(UUID tenantId, UUID previousNcId) {
            dernierTenant = tenantId;
            return reprises;
        }

        @Override
        public List<UUID> existing(UUID tenantId, UUID supplierId, List<UUID> ncIds) {
            dernierTenant = tenantId;
            if (seulementPour != null && !seulementPour.equals(supplierId)) {
                return List.of();
            }
            return ncIds.stream().filter(connus::contains).toList();
        }
    }
}
