package com.openlab.qualitos.quality.supplier.ncrecurrence.infrastructure;

import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.nonconformity.NcCategory;
import com.openlab.qualitos.quality.supplier.NonConformitySeverity;
import com.openlab.qualitos.quality.supplier.SupplierDto;
import com.openlab.qualitos.quality.supplier.SupplierService;
import com.openlab.qualitos.quality.supplier.SupplierType;
import com.openlab.qualitos.quality.supplier.SupplierValidationException;
import com.openlab.qualitos.quality.supplier.ncrecurrence.application.SupplierNcRecurrenceDto;
import com.openlab.qualitos.quality.supplier.ncrecurrence.application.SupplierNcRecurrenceService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Le rapprochement d'un écart FOURNISSEUR sur les VRAIES requêtes.
 *
 * <p>Deux choses ne se prouvent qu'ici, et ce sont exactement celles que les
 * doublures du registre interne avaient laissées passer. D'abord que les
 * requêtes TOURNENT : le chemin normal les appelle sans écart à exclure, et un
 * paramètre lié à {@code null} n'a pas de type pour PostgreSQL. Ensuite que le
 * REFUS SORT EN 400 : l'avis du module de récidive ne sert que le chemin de son
 * propre contrôleur, et la création passe par celui des fournisseurs.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("web")
class SupplierNcRecurrenceIntegrationTest {

    @Autowired SupplierService suppliers;
    @Autowired SupplierNcRecurrenceService recurrences;
    @Autowired EntityManager em;
    @Autowired TransactionTemplate tx;

    final UUID tenant = UUID.randomUUID();
    final UUID acteur = UUID.randomUUID();

    UUID fournisseur;
    UUID autreFournisseur;

    <T> T dans(Supplier<T> f) {
        return tx.execute(s -> f.get());
    }

    @BeforeEach
    void preparer() {
        TenantContext.setTenantId(tenant.toString());
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject(acteur.toString())
                .claim("tenant_id", tenant.toString()).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN_TENANT")), acteur.toString()));
        fournisseur = creerFournisseur("A");
        autreFournisseur = creerFournisseur("B");
    }

    @AfterEach
    void nettoyer() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    UUID creerFournisseur(String marque) {
        String code = "F" + marque + "-" + UUID.randomUUID().toString().substring(0, 8);
        return dans(() -> suppliers.create(new SupplierDto.CreateSupplierRequest(
                code, "Fournisseur " + marque, "MA", null,
                SupplierType.COMPONENT, acteur))).id();
    }

    UUID declarer(UUID chezQui, String piece, NcCategory famille, String nature,
                  List<UUID> recidiveDe) {
        return dans(() -> suppliers.addNonConformity(chezQui,
                new SupplierDto.CreateNonConformityRequest(
                        null, "Jeu au montage", NonConformitySeverity.MAJOR,
                        LocalDate.of(2026, 11, 2), piece, 3, false, false, null,
                        famille, nature, recidiveDe))).id();
    }

    @Test
    @DisplayName("le chemin normal tourne : ni écart à exclure, ni paramètre sans type")
    void cheminNormal() {
        UUID ancien = declarer(fournisseur, "PN-7", NcCategory.PRODUCT, "PRD-DIM", null);

        List<SupplierNcRecurrenceDto.SimilarRow> proposes = dans(() ->
                recurrences.findSimilar(fournisseur, "PRODUCT", "PRD-DIM", "PN-7", null));

        assertThat(proposes).extracting(SupplierNcRecurrenceDto.SimilarRow::id).contains(ancien);
        assertThat(proposes.get(0).reference()).startsWith("Sup-NC-");
    }

    @Test
    @DisplayName("l'écart en cours ne se propose pas à lui-même")
    void exclusionDeLEcartCourant() {
        UUID premier = declarer(fournisseur, "PN-7", NcCategory.PRODUCT, "PRD-DIM", null);
        UUID second = declarer(fournisseur, "PN-7", NcCategory.PRODUCT, "PRD-DIM", null);

        assertThat(dans(() ->
                recurrences.findSimilar(fournisseur, "PRODUCT", "PRD-DIM", "PN-7", second)))
                .extracting(SupplierNcRecurrenceDto.SimilarRow::id)
                .containsExactly(premier);
    }

    @Test
    @DisplayName("la pièce entre dans la question : une autre référence ne propose rien")
    void laPieceCompte() {
        declarer(fournisseur, "PN-7", NcCategory.PRODUCT, "PRD-DIM", null);

        assertThat(dans(() ->
                recurrences.findSimilar(fournisseur, "PRODUCT", "PRD-DIM", "PN-9", null)))
                .isEmpty();
    }

    @Test
    @DisplayName("l'écart d'un AUTRE fournisseur n'est pas candidat")
    void leFournisseurCompte() {
        declarer(autreFournisseur, "PN-7", NcCategory.PRODUCT, "PRD-DIM", null);

        // Deux fournisseurs peuvent livrer la meme piece avec le meme defaut
        // sans que ce soit le meme probleme : ce sont deux problemes, chez deux
        // entreprises, et les confondre ferait porter a l'un la recidive de
        // l'autre.
        assertThat(dans(() ->
                recurrences.findSimilar(fournisseur, "PRODUCT", "PRD-DIM", "PN-7", null)))
                .isEmpty();
    }

    @Test
    @DisplayName("la récidive reconnue est enregistrée, et la référence le dit")
    void recidiveEnregistree() {
        UUID ancien = declarer(fournisseur, "PN-7", NcCategory.PRODUCT, "PRD-DIM", null);

        SupplierDto.NonConformityResponse reprise = dans(() -> suppliers.addNonConformity(
                fournisseur, new SupplierDto.CreateNonConformityRequest(
                        null, "Le meme jeu, trois lots plus tard",
                        NonConformitySeverity.CRITICAL, LocalDate.of(2026, 12, 6),
                        "PN-7", 5, false, false, null,
                        NcCategory.PRODUCT, "PRD-DIM", List.of(ancien))));

        assertThat(reprise.reference())
                .as("la reference dit la recidive des la premiere lecture")
                .startsWith("Recur-Sup-NC-");
        assertThat(dans(() -> recurrences.previousOf(reprise.id()))).containsExactly(ancien);
        assertThat(dans(() -> recurrences.recurrencesOf(ancien))).containsExactly(reprise.id());
    }

    @Test
    @DisplayName("un écart antérieur introuvable chez CE fournisseur sort en 400, pas en 500")
    void refusEn400() {
        UUID chezLAutre = declarer(autreFournisseur, "PN-7", NcCategory.PRODUCT, "PRD-DIM", null);

        // L'avis du module de recidive ne sert que le chemin de SON controleur ;
        // la creation passe par celui des fournisseurs. Sans traduction, « cet
        // ecart est introuvable chez ce fournisseur » -- une faute de l'appelant
        // -- se presentait comme une panne du serveur.
        assertThatThrownBy(() -> declarer(fournisseur, "PN-7", NcCategory.PRODUCT, "PRD-DIM",
                List.of(chezLAutre)))
                .isInstanceOf(SupplierValidationException.class)
                .hasMessageContaining("introuvable");
    }

    @Test
    @DisplayName("au-delà de vingt écarts reconnus, le refus sort aussi en 400")
    void tropDeLiensEn400() {
        List<UUID> vingtEtUn = IntStream.range(0, 21)
                .mapToObj(i -> UUID.randomUUID()).toList();

        assertThatThrownBy(() -> declarer(fournisseur, "PN-7", NcCategory.PRODUCT, "PRD-DIM",
                vingtEtUn))
                .isInstanceOf(SupplierValidationException.class);
    }

    @Test
    @DisplayName("une création refusée ne laisse AUCUN écart en base")
    void refusSansTrace() {
        UUID chezLAutre = declarer(autreFournisseur, "PN-7", NcCategory.PRODUCT, "PRD-DIM", null);
        long avant = compterLesEcarts();

        assertThatThrownBy(() -> declarer(fournisseur, "PN-8", NcCategory.PRODUCT, "PRD-ASP",
                List.of(chezLAutre)))
                .isInstanceOf(SupplierValidationException.class);

        // La transaction emporte l'ecart avec le lien refuse : sans cela, un
        // ecart orphelin resterait, numerote « Recur- » et lie a rien du tout.
        assertThat(compterLesEcarts())
                .as("un ecart cree puis un lien rejete laisserait une reference consommee")
                .isEqualTo(avant);
    }

    @Test
    @DisplayName("un écart non classé ne se voit proposer aucune récidive")
    void sansClassementAucuneProposition() {
        declarer(fournisseur, "PN-7", null, null, null);

        // Les ecarts deja saisis ne sont pas classes, et personne ne peut le
        // faire a leur place : le classement est la question, pas une case a
        // remplir de force.
        assertThat(dans(() ->
                recurrences.findSimilar(fournisseur, "PRODUCT", "PRD-DIM", "PN-7", null)))
                .isEmpty();
    }

    long compterLesEcarts() {
        return dans(() -> ((Number) em.createNativeQuery(
                "SELECT count(*) FROM supplier_non_conformities WHERE tenant_id = ?1")
                .setParameter(1, tenant).getSingleResult()).longValue());
    }
}
