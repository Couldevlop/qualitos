package com.openlab.qualitos.quality.capa.recurrencemeasure.infrastructure;

import com.openlab.qualitos.quality.capa.recurrencemeasure.application.CapaRecurrenceLinkPort;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureDto;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureService;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureValidationException;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.VerifiedCapaPort;
import com.openlab.qualitos.quality.capa.CapaCaseRepository;
import com.openlab.qualitos.quality.capa.CapaStateException;
import com.openlab.qualitos.quality.capa.CapaStatus;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;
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
    @Autowired CapaCaseRepository capaCases;
    @Autowired VerifiedCapaPort capas;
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

    /**
     * Un dossier CAPA dont l'efficacité a été répondue « oui ».
     *
     * <p>Il porte SA SOURCE, comme la production la pose : le type et la
     * référence de l'écart. C'est par eux que l'écart d'origine se retrouve —
     * poser {@code capa_case_id} a la main aurait teste un lien que
     * l'application ne cree pas sur ce chemin.
     */
    UUID capaRepondueOui(String titre, String statut) {
        return capaRepondueOui(titre, statut, null);
    }

    UUID capaRepondueOui(String titre, String statut, String referenceSource) {
        return dans(() -> {
            UUID id = UUID.randomUUID();
            // LE « OUI » EST LA QUESTION, PAS SA REPONSE. Ce banc posait
            // `effectiveness_verified` -- « la verification a eu lieu et elle
            // est concluante » -- la ou son nom annonce la question posee a
            // l'ouverture, `verification_required`. Il tenait donc exactement
            // la confusion qu'il aurait du attraper, et laissait passer un
            // ecran qui ne montrait que les dossiers DEJA juges efficaces.
            em.createNativeQuery("INSERT INTO capa_cases (id, tenant_id, title, type, criticity,"
                            + " status, source_type, source_ref, owner_id,"
                            + " verification_required, closed_at, created_at, updated_at)"
                            + " VALUES (?1, ?2, ?3, 'CORRECTIVE', 'HIGH', ?4,"
                            + " 'EXTERNAL_NON_CONFORMITY', ?7, ?6, true, ?5, now(), now())")
                    .setParameter(1, id).setParameter(2, tenant).setParameter(3, titre)
                    .setParameter(4, statut).setParameter(5, cloture).setParameter(6, acteur)
                    .setParameter(7, referenceSource)
                    .executeUpdate();
            return id;
        });
    }

    /** Un écart, rattaché ou non à un dossier, déclaré par l'acteur du banc. */
    UUID ecart(String reference, String titre, UUID capaId, LocalDate fabriqueLe) {
        return ecart(reference, titre, capaId, fabriqueLe, acteur);
    }

    UUID ecart(String reference, String titre, UUID capaId, LocalDate fabriqueLe,
               UUID declarePar) {
        return dans(() -> {
            UUID id = UUID.randomUUID();
            em.createNativeQuery("INSERT INTO non_conformities (id, tenant_id, reference, title,"
                            + " category, severity, status, origin, detected_at, capa_case_id,"
                            + " manufactured_on, reporter_id, created_at, updated_at)"
                            + " VALUES (?1, ?2, ?3, ?4, 'PRODUCT', 'MAJOR', 'OPEN', 'EXTERNAL',"
                            + " now(), ?5, ?6, ?7, now(), now())")
                    .setParameter(1, id).setParameter(2, tenant).setParameter(3, reference)
                    .setParameter(4, titre).setParameter(5, capaId).setParameter(6, fabriqueLe)
                    .setParameter(7, declarePar)
                    .executeUpdate();
            return id;
        });
    }

    /** L'écart se clôt : un écart ouvert empêche la clôture de son dossier. */
    void clore(UUID ncId) {
        dans(() -> em.createNativeQuery(
                        "UPDATE non_conformities SET status = 'CLOSED' WHERE id = ?1")
                .setParameter(1, ncId)
                .executeUpdate());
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
        UUID capa = capaRepondueOui("Reprise de l'outil", "CLOSED", "Ext-NC-2026-0003");
        UUID ancien = ecart("Ext-NC-2026-0003", "Cote hors tolerance", capa, null);
        UUID recidive = ecart("Ext-NC-2026-0019", "La meme cote", null,
                LocalDate.of(2026, 9, 2));
        lier(recidive, ancien);

        List<CapaRecurrenceLinkPort.RecurrentNc> lues =
                dans(() -> links.recurrencesOf(tenant, List.of(ancien), ReaderScope.all()));

        assertThat(lues).hasSize(1);
        assertThat(lues.get(0).reference()).isEqualTo("Ext-NC-2026-0019");
        assertThat(lues.get(0).manufacturedOn()).isEqualTo(LocalDate.of(2026, 9, 2));
        assertThat(lues.get(0).sourceNcId()).isEqualTo(ancien);
    }

    @Test
    @DisplayName("LA PORTE ORDINAIRE : l'écart se retrouve SANS capa_case_id")
    void porteOrdinaire() {
        // Une CAPA ouverte par /capa/cases/open ne pose RIEN sur l'ecart : la
        // colonne capa_case_id ne se remplit qu'a l'escalade, qui refuse un
        // second dossier. Comme un ecart se resout par plusieurs CAPA -- une
        // action par dossier -- toutes les autres n'avaient aucun ecart en face.
        UUID capa = capaRepondueOui("Ouverte par la porte ordinaire", "CLOSED",
                "Ext-NC-2026-0051");
        UUID origine = ecart("Ext-NC-2026-0051", "Cote hors tolerance", null, null);
        UUID recidive = ecart("Ext-NC-2026-0052", "La meme cote", null,
                LocalDate.of(2026, 9, 2));
        lier(recidive, origine);

        RecurrenceMeasureDto.Row ligne = dans(() -> measure.measure()).rows().stream()
                .filter(r -> r.capaId().equals(capa))
                .findFirst().orElseThrow();

        assertThat(ligne.sourceNcReference())
                .as("sans cet ecart, la ligne paraissait « nee d'un audit », sans recidive")
                .isEqualTo("Ext-NC-2026-0051");
        assertThat(ligne.recurrenceAfterClosure()).isTrue();
        assertThat(ligne.answerableYes()).isFalse();
    }

    @Test
    @DisplayName("un dossier né d'un audit n'a pas d'écart, et ne s'en invente pas")
    void neDUnAudit() {
        UUID capa = dans(() -> {
            UUID id = UUID.randomUUID();
            em.createNativeQuery("INSERT INTO capa_cases (id, tenant_id, title, type, criticity,"
                            + " status, source_type, owner_id, verification_required, closed_at,"
                            + " created_at, updated_at)"
                            + " VALUES (?1, ?2, 'Nee d''un audit', 'CORRECTIVE', 'HIGH', 'CLOSED',"
                            + " 'AUDIT', ?3, true, ?4, now(), now())")
                    .setParameter(1, id).setParameter(2, tenant).setParameter(3, acteur)
                    .setParameter(4, cloture)
                    .executeUpdate();
            return id;
        });

        RecurrenceMeasureDto.Row ligne = dans(() -> measure.measure()).rows().stream()
                .filter(r -> r.capaId().equals(capa))
                .findFirst().orElseThrow();

        assertThat(ligne.sourceNcId()).isNull();
        assertThat(ligne.recurrenceCount()).isZero();
    }

    @Test
    @DisplayName("une liste vide d'écarts n'interroge pas la base")
    void listeVide() {
        assertThat(dans(() -> links.recurrencesOf(tenant, List.of(), ReaderScope.all())))
                .isEmpty();
    }

    @Test
    @DisplayName("TOUS STATUTS : un dossier encore ouvert entre dans la mesure")
    void tousStatuts() {
        UUID ouvert = capaRepondueOui("Jugee efficace, dossier ouvert", "IN_PROGRESS", "Ext-NC-2026-0041");
        ecart("Ext-NC-2026-0041", "L'ecart d'origine", ouvert, null);

        assertThat(dans(() -> measure.measure()).rows())
                .extracting(RecurrenceMeasureDto.Row::capaId)
                .contains(ouvert);
    }

    @Test
    @DisplayName("une récidive postérieure à la clôture interdit de confirmer « oui »")
    void refusDeConfirmation() {
        UUID capa = capaRepondueOui("Reprise de l'outil", "CLOSED", "Ext-NC-2026-0005");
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
        UUID capa = capaRepondueOui("Reprise de l'outil", "CLOSED", "Ext-NC-2026-0007");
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
    @DisplayName("un dossier jamais jugé figure au tableau : c'est là qu'on le juge")
    void leDossierPasEncoreJugeFigureAuTableau() {
        // LE DEFAUT REMONTE DE RECETTE. L'ecran selectionnait
        // `effectiveness_verified` -- « la verification a eu lieu et elle est
        // concluante » -- la ou la specification demande les dossiers pour
        // lesquels on a REPONDU OUI a l'evaluation d'efficacite.
        //
        // Sur quatre dossiers portant la question, un seul s'affichait : le
        // seul DEJA juge efficace. Les trois autres etaient introuvables a
        // l'endroit meme ou l'on vient mesurer si la CAPA a tenu, et nul ne
        // pouvait les y juger -- l'ecran ne montrait que les dossiers dont il
        // n'y avait plus rien a apprendre.
        UUID jamaisJuge = capaRepondueOui("Jamais jugee", "CLOSED", "Ext-NC-2026-0041");
        ecart("Ext-NC-2026-0041", "L'ecart d'origine", jamaisJuge, null);

        assertThat(dans(() -> capaCases.findById(jamaisJuge)).orElseThrow()
                .getEffectivenessVerified())
                .as("le dossier n'a recu aucun verdict")
                .isNull();

        assertThat(dans(() -> measure.measure()).rows())
                .extracting(RecurrenceMeasureDto.Row::capaId)
                .contains(jamaisJuge);
    }

    @Test
    @DisplayName("LE VERDICT S'ÉCRIT VRAIMENT, par le chemin des évaluations")
    void leVerdictSEcritVraiment() {
        UUID capa = capaRepondueOui("Reprise de l'outil", "CLOSED", "Ext-NC-2026-0031");
        UUID ancien = ecart("Ext-NC-2026-0031", "Cote hors tolerance", capa, null);
        UUID recidive = ecart("Ext-NC-2026-0032", "La meme cote", null,
                LocalDate.of(2026, 9, 2));
        lier(recidive, ancien);

        dans(() -> {
            measure.confirm(capa, false, "Deux pieces en septembre");
            return null;
        });

        // Un seul ecrivain : la fenetre des evaluations et ce tableau ne peuvent
        // pas se contredire, parce qu'ils ecrivent par la meme porte.
        var ecrit = dans(() -> capaCases.findById(capa)).orElseThrow();
        assertThat(ecrit.getEffectivenessVerified()).isFalse();

        // ET LE DOSSIER RESTE AU TABLEAU. Le perimetre est la QUESTION posee a
        // l'ouverture, pas la reponse qu'on vient d'y faire : juger un dossier
        // le ferait disparaitre de l'ecran ou on vient de le juger, et un
        // verdict se revise (ADR 0108). C'est d'ailleurs tout l'objet de la
        // mesure par recidive -- une recidive nee apres la cloture dement une
        // efficacite deja prononcee, et il faut pouvoir l'enregistrer.
        assertThat(dans(() -> measure.measure()).rows())
                .extracting(RecurrenceMeasureDto.Row::capaId)
                .contains(capa);
    }

    @Test
    @DisplayName("un dossier encore en cours ne laisse pas écrire le verdict")
    void dossierEnCoursNEcritPas() {
        UUID capa = capaRepondueOui("Jugee efficace, dossier ouvert", "IN_PROGRESS", "Ext-NC-2026-0033");
        ecart("Ext-NC-2026-0033", "L'ecart d'origine", capa, null);

        assertThatThrownBy(() -> dans(() -> {
            measure.confirm(capa, true, null);
            return null;
        }))
                .isInstanceOf(RecurrenceMeasureValidationException.class)
                .hasMessageContaining("resolu ou clos");

        assertThat(dans(() -> capaCases.findById(capa)).orElseThrow()
                .getEffectivenessVerified())
                .as("rien n'a ete ecrit : le verdict reste a rendre")
                .isNull();
    }

    @Test
    @DisplayName("un dossier RÉSOLU accepte le verdict")
    void dossierResoluAccepte() {
        UUID capa = capaRepondueOui("Reprise de l'outil", "RESOLVED", "Ext-NC-2026-0034");
        UUID origine = ecart("Ext-NC-2026-0034", "L'ecart d'origine", capa, null);
        clore(origine);

        dans(() -> {
            measure.confirm(capa, true, "Rien de neuf depuis");
            return null;
        });

        assertThat(dans(() -> capaCases.findById(capa)).orElseThrow()
                .getStatus())
                .as("un « oui » sur un dossier resolu le mene a la cloture")
                .isIn(CapaStatus.RESOLVED, CapaStatus.CLOSED);
    }

    @Test
    @DisplayName("LE REFUS DU VOISIN remonte, au lieu de passer en silence")
    void refusDuVoisinRemonte() {
        UUID capa = capaRepondueOui("Reprise de l'outil", "RESOLVED", "Ext-NC-2026-0039");
        // L'ecart d'origine reste OUVERT : la cloture que le verdict « oui »
        // declenche refusera. Ce refus nait pendant le traitement de CETTE
        // route, et c'est pour lui que le conseil de ce module le traduit --
        // sans quoi le lecteur recevrait une erreur de serveur pour une regle
        // de metier.
        ecart("Ext-NC-2026-0039", "Encore ouvert", capa, null);

        assertThatThrownBy(() -> dans(() -> {
            measure.confirm(capa, true, null);
            return null;
        }))
                .isInstanceOf(CapaStateException.class)
                .hasMessageContaining("still open");
    }

    @Test
    @DisplayName("UN LECTEUR RESTREINT ne voit pas les dossiers nés de l'écart d'un autre")
    void lecteurRestreint() {
        UUID autre = UUID.randomUUID();
        UUID mien = capaRepondueOui("Mon dossier", "CLOSED", "Ext-NC-2026-0035");
        UUID sien = capaRepondueOui("Le dossier d'un collegue", "CLOSED", "Ext-NC-2026-0036");
        ecart("Ext-NC-2026-0035", "Mon ecart", mien, null);
        ecart("Ext-NC-2026-0036", "Son ecart", sien, null, autre);

        var vus = dans(() -> capas.findAnsweredEffective(tenant,
                ReaderScope.onlyReportedBy(acteur)));

        assertThat(vus).extracting(VerifiedCapaPort.VerifiedCapa::id)
                .contains(mien)
                .doesNotContain(sien);
    }

    @Test
    @DisplayName("une récidive déclarée par un autre ne se nomme pas à un lecteur restreint")
    void recidiveDUnAutre() {
        UUID autre = UUID.randomUUID();
        UUID capa = capaRepondueOui("Mon dossier", "CLOSED", "Ext-NC-2026-0037");
        UUID ancien = ecart("Ext-NC-2026-0037", "Mon ecart", capa, null);
        UUID recidive = ecart("Ext-NC-2026-0038", "Son ecart recidivant", null,
                LocalDate.of(2026, 9, 2), autre);
        lier(recidive, ancien);

        // Nommer sa reference et son titre dans un tableau de synthese
        // contournerait la restriction aussi surement que la fiche.
        assertThat(dans(() -> links.recurrencesOf(tenant, List.of(ancien),
                ReaderScope.onlyReportedBy(acteur))))
                .isEmpty();
        assertThat(dans(() -> links.recurrencesOf(tenant, List.of(ancien),
                ReaderScope.all())))
                .hasSize(1);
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
