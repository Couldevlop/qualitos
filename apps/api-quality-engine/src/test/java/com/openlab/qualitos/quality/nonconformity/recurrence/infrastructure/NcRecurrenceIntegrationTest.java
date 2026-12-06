package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import com.openlab.qualitos.quality.authz.application.AuthorizationService;
import com.openlab.qualitos.quality.authz.application.AuthzDto;
import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.authz.domain.SystemRole;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.nonconformity.NcCategory;
import com.openlab.qualitos.quality.nonconformity.NcDto;
import com.openlab.qualitos.quality.nonconformity.NcService;
import com.openlab.qualitos.quality.nonconformity.NcSeverity;
import com.openlab.qualitos.quality.nonconformity.NcValidationException;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceDto;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceNotFoundException;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceService;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Le rapprochement de récidive sur les VRAIES requêtes.
 *
 * <p>Deux choses ne se prouvent qu'ici. D'abord que les requêtes TOURNENT : le
 * chemin normal les appelle sans écart à exclure et sans restriction de lecture,
 * et un paramètre lié à {@code null} n'a pas de type pour PostgreSQL — un banc
 * sur ports simulés aurait laissé passer une requête que la base refuse.
 * Ensuite que la portée FILTRE, et pas seulement qu'elle a été transmise.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("web")
class NcRecurrenceIntegrationTest {

    @Autowired AuthorizationService authorization;
    @Autowired NcService ncs;
    @Autowired NcRecurrenceService recurrences;
    @Autowired EntityManager em;
    @Autowired TransactionTemplate tx;

    final UUID tenant = UUID.randomUUID();
    final UUID admin = UUID.randomUUID();
    final UUID marie = UUID.randomUUID();
    final UUID paul = UUID.randomUUID();

    UUID produit;

    <T> T dans(Supplier<T> f) {
        return tx.execute(s -> f.get());
    }

    void connecte(UUID user, String... roles) {
        TenantContext.setTenantId(tenant.toString());
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject(user.toString())
                .claim("tenant_id", tenant.toString()).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
                Arrays.stream(roles).map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList(),
                user.toString()));
    }

    @BeforeEach
    void preparer() {
        connecte(admin, "ADMIN_TENANT");
        produit = dans(() -> {
            UUID id = UUID.randomUUID();
            em.createNativeQuery("INSERT INTO products (id, tenant_id, code, designation, status,"
                            + " created_by, created_at, updated_at)"
                            + " VALUES (?1, ?2, ?3, 'Bague d''etancheite', 'ACTIVE', ?4, now(), now())")
                    .setParameter(1, id).setParameter(2, tenant)
                    .setParameter(3, "P-" + id.toString().substring(0, 8))
                    .setParameter(4, admin)
                    .executeUpdate();
            return id;
        });
    }

    @AfterEach
    void nettoyer() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    /** L'utilisateur garde ses droits livrés, moins « voir toutes les NC ». */
    void restreindreLesUtilisateurs() {
        connecte(admin, "ADMIN_TENANT");
        EnumSet<Permission> droits = EnumSet.noneOf(Permission.class);
        for (Permission p : Permission.values()) {
            if (p.grantedByDefaultTo(SystemRole.USER)) droits.add(p);
        }
        droits.remove(Permission.NC_VIEW_ALL);
        dans(() -> authorization.updateRole("USER", new AuthzDto.RoleCommand(null, null, null,
                droits.stream().map(Permission::code).toList())));
    }

    UUID declarer(String titre, String nature, List<UUID> recidiveDe, LocalDate fabriqueLe) {
        return dans(() -> ncs.create(new NcDto.CreateRequest(titre, "Constat", NcCategory.PRODUCT,
                nature, NcSeverity.MINOR, Instant.now(), null, null, null, null, null, null,
                produit, null, null, null, null, null, List.of(), recidiveDe, fabriqueLe))).id();
    }

    @Test
    @DisplayName("le chemin normal tourne : ni écart à exclure, ni restriction de lecture")
    void cheminNormal() {
        connecte(paul, "QUALITY_MANAGER");
        UUID ancien = declarer("Cote hors tolerance", "PRD-DIM", null, null);

        List<NcRecurrenceDto.SimilarRow> proposes =
                dans(() -> recurrences.findSimilar("PRODUCT", "PRD-DIM", produit, null));

        assertThat(proposes).extracting(NcRecurrenceDto.SimilarRow::id).contains(ancien);
        assertThat(proposes.get(0).title()).isNotBlank();
    }

    @Test
    @DisplayName("l'écart en cours ne se propose pas à lui-même")
    void exclusionDeLEcartCourant() {
        connecte(paul, "QUALITY_MANAGER");
        UUID premier = declarer("Cote hors tolerance", "PRD-DIM", null, null);
        UUID second = declarer("Cote hors tolerance encore", "PRD-DIM", null, null);

        assertThat(dans(() -> recurrences.findSimilar("PRODUCT", "PRD-DIM", produit, second)))
                .extracting(NcRecurrenceDto.SimilarRow::id)
                .containsExactly(premier);
    }

    @Test
    @DisplayName("un autre classement ne propose rien : la nature compte")
    void laNatureCompte() {
        connecte(paul, "QUALITY_MANAGER");
        declarer("Cote hors tolerance", "PRD-DIM", null, null);

        assertThat(dans(() -> recurrences.findSimilar("PRODUCT", "PRD-ASP", produit, null)))
                .isEmpty();
    }

    @Test
    @DisplayName("la récidive reconnue est enregistrée, et se relit")
    void recidiveEnregistree() {
        connecte(paul, "QUALITY_MANAGER");
        UUID ancien = declarer("Cote hors tolerance", "PRD-DIM", null, null);

        UUID repris = declarer("Cote hors tolerance, de nouveau", "PRD-DIM",
                List.of(ancien), LocalDate.of(2026, 3, 17));

        assertThat(dans(() -> recurrences.previousOf(repris))).containsExactly(ancien);
    }

    @Test
    @DisplayName("une récidive reconnue sans date de fabrication ne crée RIEN")
    void dateExigee() {
        connecte(paul, "QUALITY_MANAGER");
        UUID ancien = declarer("Cote hors tolerance", "PRD-DIM", null, null);

        assertThatThrownBy(() -> declarer("Sans date", "PRD-DIM", List.of(ancien), null))
                .isInstanceOf(NcValidationException.class);

        assertThat(dans(() -> recurrences.findSimilar("PRODUCT", "PRD-DIM", produit, null)))
                .as("l'ecart refuse ne doit pas rester en base")
                .extracting(NcRecurrenceDto.SimilarRow::id)
                .containsExactly(ancien);
    }

    @Test
    @DisplayName("un lecteur restreint ne se voit proposer que ses propres écarts")
    void porteeSurLesPropositions() {
        restreindreLesUtilisateurs();
        connecte(paul, "QUALITY_MANAGER");
        declarer("Ecart de Paul", "PRD-DIM", null, null);
        connecte(marie, "USER");
        UUID sien = declarer("Ecart de Marie", "PRD-DIM", null, null);

        connecte(marie, "USER");
        assertThat(dans(() -> recurrences.findSimilar("PRODUCT", "PRD-DIM", produit, null)))
                .as("sans « voir toutes les NC », l'ecart d'un collegue n'existe pas")
                .extracting(NcRecurrenceDto.SimilarRow::id)
                .containsExactly(sien);
    }

    @Test
    @DisplayName("la fenêtre de relecture d'un écart hors portée est introuvable")
    void porteeSurLaRelecture() {
        restreindreLesUtilisateurs();
        connecte(paul, "QUALITY_MANAGER");
        UUID celuiDePaul = declarer("Ecart de Paul", "PRD-DIM", null, null);

        connecte(marie, "USER");
        assertThatThrownBy(() -> dans(() -> recurrences.summary(celuiDePaul)))
                .as("la cause racine et les actions d'un autre ecart ne se lisent pas par ce chemin")
                .isInstanceOf(NcRecurrenceNotFoundException.class);
    }

    @Test
    @DisplayName("un lecteur restreint ne peut pas se lier à l'écart d'un autre")
    void porteeSurLaDeclaration() {
        restreindreLesUtilisateurs();
        connecte(paul, "QUALITY_MANAGER");
        UUID celuiDePaul = declarer("Ecart de Paul", "PRD-DIM", null, null);

        connecte(marie, "USER");
        assertThatThrownBy(() -> declarer("Ecart de Marie", "PRD-DIM",
                List.of(celuiDePaul), LocalDate.of(2026, 3, 17)))
                .as("le refus dit « introuvable », et n'apprend donc pas que cet ecart existe")
                .isInstanceOf(NcValidationException.class);
    }

    @Test
    @DisplayName("la relecture rend le constat et la cause racine de l'écart")
    void relectureDuNecessaire() {
        connecte(paul, "QUALITY_MANAGER");
        UUID ancien = declarer("Cote hors tolerance", "PRD-DIM", null, null);

        NcRecurrenceDto.Summary resume = dans(() -> recurrences.summary(ancien));

        assertThat(resume.reference()).isNotBlank();
        assertThat(resume.title()).isEqualTo("Cote hors tolerance");
        assertThat(resume.description()).isEqualTo("Constat");
    }
}
