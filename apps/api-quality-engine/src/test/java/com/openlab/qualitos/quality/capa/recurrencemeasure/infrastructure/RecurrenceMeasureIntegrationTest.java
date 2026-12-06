package com.openlab.qualitos.quality.capa.recurrencemeasure.infrastructure;

import com.openlab.qualitos.quality.capa.recurrencemeasure.application.CapaRecurrenceLinkPort;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureDto;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureService;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureValidationException;
import com.openlab.qualitos.quality.common.TenantContext;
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
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * La mesure par récidive sur les VRAIES requêtes.
 *
 * <p>Ce que les doublures ne peuvent pas voir : la requête groupée tourne avec
 * son {@code in :sources} et sa jointure sur l'écart récidivant, la requête
 * dérivée « efficacité répondue oui, tous statuts » existe vraiment, et le
 * refus de verdict traverse la couche web.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("web")
class RecurrenceMeasureIntegrationTest {

    @Autowired RecurrenceMeasureService measure;
    @Autowired CapaRecurrenceLinkPort links;
    @Autowired EntityManager em;
    @Autowired TransactionTemplate tx;

    final UUID tenant = UUID.randomUUID();
    final UUID acteur = UUID.randomUUID();
    final Instant cloture = Instant.parse("2026-06-30T10:00:00Z");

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
    }

    @AfterEach
    void nettoyer() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    /** Un dossier CAPA dont l'efficacité a été répondue « oui ». */
    UUID capaRepondueOui(String titre, String statut) {
        return dans(() -> {
            UUID id = UUID.randomUUID();
            em.createNativeQuery("INSERT INTO capa_cases (id, tenant_id, title, type, criticity,"
                            + " status, source_type, owner_id, effectiveness_verified, closed_at,"
                            + " created_at, updated_at)"
                            + " VALUES (?1, ?2, ?3, 'CORRECTIVE', 'HIGH', ?4, 'EXTERNAL_NON_CONFORMITY', ?6, true, ?5,"
                            + " now(), now())")
                    .setParameter(1, id).setParameter(2, tenant).setParameter(3, titre)
                    .setParameter(4, statut).setParameter(5, cloture).setParameter(6, acteur)
                    .executeUpdate();
            return id;
        });
    }

    /** Un écart, rattaché ou non à un dossier. */
    UUID ecart(String reference, String titre, UUID capaId, LocalDate fabriqueLe) {
        return dans(() -> {
            UUID id = UUID.randomUUID();
            em.createNativeQuery("INSERT INTO non_conformities (id, tenant_id, reference, title,"
                            + " category, severity, status, origin, detected_at, capa_case_id,"
                            + " manufactured_on, created_at, updated_at)"
                            + " VALUES (?1, ?2, ?3, ?4, 'PRODUCT', 'MAJOR', 'OPEN', 'EXTERNAL',"
                            + " now(), ?5, ?6, now(), now())")
                    .setParameter(1, id).setParameter(2, tenant).setParameter(3, reference)
                    .setParameter(4, titre).setParameter(5, capaId).setParameter(6, fabriqueLe)
                    .executeUpdate();
            return id;
        });
    }

    void lier(UUID recidive, UUID ancien) {
        dans(() -> em.createNativeQuery("INSERT INTO nc_recurrence_links (id, tenant_id, nc_id,"
                        + " previous_nc_id, declared_at, declared_by_id, declared_by_name)"
                        + " VALUES (?1, ?2, ?3, ?4, now(), ?5, 'Banc')")
                .setParameter(1, UUID.randomUUID()).setParameter(2, tenant)
                .setParameter(3, recidive).setParameter(4, ancien).setParameter(5, acteur)
                .executeUpdate());
    }

    @Test
    @DisplayName("la requête groupée tourne, et rapporte le jour de fabrication")
    void requeteGroupeeTourne() {
        UUID capa = capaRepondueOui("Reprise de l'outil", "CLOSED");
        UUID ancien = ecart("Ext-NC-2026-0003", "Cote hors tolerance", capa, null);
        UUID recidive = ecart("Ext-NC-2026-0019", "La meme cote", null,
                LocalDate.of(2026, 9, 2));
        lier(recidive, ancien);

        List<CapaRecurrenceLinkPort.RecurrentNc> lues =
                dans(() -> links.recurrencesOf(tenant, List.of(ancien)));

        assertThat(lues).hasSize(1);
        assertThat(lues.get(0).reference()).isEqualTo("Ext-NC-2026-0019");
        assertThat(lues.get(0).manufacturedOn()).isEqualTo(LocalDate.of(2026, 9, 2));
        assertThat(lues.get(0).sourceNcId()).isEqualTo(ancien);
    }

    @Test
    @DisplayName("une liste vide d'écarts n'interroge pas la base")
    void listeVide() {
        assertThat(dans(() -> links.recurrencesOf(tenant, List.of()))).isEmpty();
    }

    @Test
    @DisplayName("TOUS STATUTS : un dossier encore ouvert entre dans la mesure")
    void tousStatuts() {
        UUID ouvert = capaRepondueOui("Jugee efficace, dossier ouvert", "IN_PROGRESS");
        ecart("Ext-NC-2026-0041", "L'ecart d'origine", ouvert, null);

        assertThat(dans(() -> measure.measure()).rows())
                .extracting(RecurrenceMeasureDto.Row::capaId)
                .contains(ouvert);
    }

    @Test
    @DisplayName("une récidive postérieure à la clôture interdit de confirmer « oui »")
    void refusDeConfirmation() {
        UUID capa = capaRepondueOui("Reprise de l'outil", "CLOSED");
        UUID ancien = ecart("Ext-NC-2026-0005", "Cote hors tolerance", capa, null);
        UUID recidive = ecart("Ext-NC-2026-0020", "La meme cote", null,
                LocalDate.of(2026, 9, 2));
        lier(recidive, ancien);

        assertThatThrownBy(() -> dans(() -> {
            measure.confirm(capa, true, "Deux pieces en septembre");
            return null;
        }))
                .isInstanceOf(RecurrenceMeasureValidationException.class)
                .hasMessageContaining("APRES");
    }

    @Test
    @DisplayName("la ligne porte l'écart d'origine, ses récidives et le compte")
    void laLigneEstComplete() {
        UUID capa = capaRepondueOui("Reprise de l'outil", "CLOSED");
        UUID ancien = ecart("Ext-NC-2026-0007", "Cote hors tolerance", capa, null);
        UUID recidive = ecart("Ext-NC-2026-0021", "La meme cote", null,
                LocalDate.of(2026, 3, 17));
        lier(recidive, ancien);

        RecurrenceMeasureDto.Row ligne = dans(() -> measure.measure()).rows().stream()
                .filter(r -> r.capaId().equals(capa))
                .findFirst().orElseThrow();

        assertThat(ligne.sourceNcReference()).isEqualTo("Ext-NC-2026-0007");
        assertThat(ligne.recurrences()).extracting(RecurrenceMeasureDto.RecurrentRow::reference)
                .containsExactly("Ext-NC-2026-0021");
        // Les recidives RECUES du meme type : la cochee et l'actuelle.
        assertThat(ligne.recurrenceCount()).isEqualTo(2);
        assertThat(ligne.recurrenceBeforeClosure()).isTrue();
        assertThat(ligne.answerableNo()).isFalse();
    }

    @Test
    @DisplayName("un dossier sans écart d'origine ne fait pas tomber la page")
    void sansEcartDOrigine() {
        UUID capa = capaRepondueOui("Action nee d'un audit", "CLOSED");

        assertThat(dans(() -> measure.measure()).rows())
                .extracting(RecurrenceMeasureDto.Row::capaId)
                .contains(capa);
    }
}
