package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.standards.suggestion.domain.Assessment;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLinkType;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import com.openlab.qualitos.quality.standards.suggestion.domain.DocumentRef;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestion;
import com.openlab.qualitos.quality.standards.suggestion.domain.RefusalReason;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionOrigin;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStateException;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStatus;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionTarget;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionVerdict;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Le registre des suggestions sur un VRAI PostgreSQL, schéma posé par Flyway (V199).
 *
 * <p>Le profil {@code test} bâtit H2 depuis les entités : la migration n'y tourne
 * pas, et ses contrôles ({@code CHECK}, unicité) ne s'y appliquent pas. Ici,
 * l'adaptateur écrit et relit par le schéma réel : une colonne oubliée, une
 * valeur d'énumération absente d'un {@code CHECK} se verraient avant la production.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class EvidenceSuggestionsOnPostgresTest {

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void surLeVraiServeur(DynamicPropertyRegistry registre) {
        registre.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registre.add("spring.datasource.username", POSTGRES::getUsername);
        registre.add("spring.datasource.password", POSTGRES::getPassword);
        registre.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registre.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registre.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registre.add("spring.flyway.enabled", () -> "true");
        registre.add("spring.flyway.locations", () -> "classpath:db/migration");
        registre.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        registre.add("spring.flyway.user", POSTGRES::getUsername);
        registre.add("spring.flyway.password", POSTGRES::getPassword);
        registre.add("spring.security.oauth2.resourceserver.jwt.issuer-uri",
                () -> "http://localhost:9999/realms/test");
    }

    @Autowired EvidenceSuggestionRepositoryAdapter repository;
    @Autowired JdbcTemplate jdbc;
    @Autowired UnproposedAnalysisRepositoryAdapter unproposed;
    @Autowired PlatformTransactionManager transactions;

    static final Instant NOW = Instant.parse("2026-12-18T09:00:00Z");

    static SuggestionOrigin origin(UUID evidence) {
        return new SuggestionOrigin(evidence, UUID.randomUUID(), new ClauseKey("iso-9001", "5.2"),
                new DocumentRef(UUID.randomUUID(), "Politique qualité v3.2", UUID.randomUUID(), 3,
                        "PUBLISHED", true, "a".repeat(64)));
    }

    static EvidenceSuggestion pending(UUID tenant, UUID evidence, String clause, Instant at) {
        return EvidenceSuggestion.propose(UUID.randomUUID(), tenant, origin(evidence),
                new SuggestionTarget(UUID.randomUUID(), new ClauseKey("iso-14001", clause), CatalogueLinkType.EQUIVALENT),
                new Assessment(SuggestionVerdict.PARTIAL, 92, "Il manque l'environnement",
                        "Nous nous engageons à améliorer", 1, List.of("Prévention des pollutions", "Protection"), true),
                at);
    }

    @Test
    void une_suggestion_s_ecrit_se_relit_et_garde_sa_decision() {
        UUID tenant = UUID.randomUUID();
        UUID evidence = UUID.randomUUID();
        EvidenceSuggestion s = repository.save(pending(tenant, evidence, "5.2", NOW));

        EvidenceSuggestion read = repository.findById(tenant, s.getId()).orElseThrow();
        assertThat(read.getAssessment().missing()).containsExactly("Prévention des pollutions", "Protection");
        assertThat(read.getAssessment().textTruncated()).isTrue();
        assertThat(read.getOrigin().document().signed()).isTrue();
        assertThat(read.getStatus()).isEqualTo(SuggestionStatus.PENDING);
        assertThat(repository.existsFor(tenant, evidence, new ClauseKey("iso-14001", "5.2"))).isTrue();
        assertThat(repository.existsFor(tenant, evidence, new ClauseKey("iso-14001", "7.5"))).isFalse();

        read.refuse(UUID.randomUUID(), NOW.plusSeconds(60), RefusalReason.INSUFFICIENT_CONTENT);
        repository.save(read);
        EvidenceSuggestion refused = repository.findById(tenant, s.getId()).orElseThrow();
        assertThat(refused.getStatus()).isEqualTo(SuggestionStatus.REFUSED);
        assertThat(refused.getRefusalReason()).isEqualTo(RefusalReason.INSUFFICIENT_CONTENT);
        assertThat(refused.getDecidedAt()).isEqualTo(NOW.plusSeconds(60));
    }

    @Test
    void chaque_decision_et_le_lien_trop_faible_passent_les_controles_du_schema() {
        UUID tenant = UUID.randomUUID();
        EvidenceSuggestion accepted = pending(tenant, UUID.randomUUID(), "5.2", NOW);
        accepted.acceptAsPartial(UUID.randomUUID(), NOW);
        repository.save(accepted);
        EvidenceSuggestion weak = EvidenceSuggestion.tooWeak(UUID.randomUUID(), tenant, origin(UUID.randomUUID()),
                new SuggestionTarget(UUID.randomUUID(), new ClauseKey("iso-45001", "6.1"), CatalogueLinkType.RELATED),
                NOW);
        repository.save(weak);

        EvidenceSuggestion readWeak = repository.findById(tenant, weak.getId()).orElseThrow();
        assertThat(readWeak.getAssessment()).isNull();
        assertThat(readWeak.getStatus()).isEqualTo(SuggestionStatus.NOT_PROPOSED);
        assertThat(repository.findById(tenant, accepted.getId()).orElseThrow().getStatus())
                .isEqualTo(SuggestionStatus.ACCEPTED_PARTIAL);
    }

    @Test
    void la_liste_est_propre_au_client_et_la_plus_recente_d_abord() {
        UUID tenant = UUID.randomUUID();
        EvidenceSuggestion older = repository.save(pending(tenant, UUID.randomUUID(), "5.2", NOW));
        EvidenceSuggestion newer = repository.save(pending(tenant, UUID.randomUUID(), "5.2", NOW.plusSeconds(5)));
        repository.save(pending(UUID.randomUUID(), UUID.randomUUID(), "5.2", NOW));

        assertThat(repository.findByTenant(tenant)).extracting(EvidenceSuggestion::getId)
                .containsExactly(newer.getId(), older.getId());
        assertThat(repository.findById(UUID.randomUUID(), older.getId())).isEmpty();
    }

    @Test
    void une_preuve_ne_se_propose_qu_une_fois_par_clause_visee() {
        UUID tenant = UUID.randomUUID();
        UUID evidence = UUID.randomUUID();
        repository.save(pending(tenant, evidence, "5.2", NOW));
        assertThatThrownBy(() -> repository.save(pending(tenant, evidence, "5.2", NOW)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void accepter_et_refuser_en_meme_temps_ne_peuvent_aboutir_tous_deux() {
        UUID tenant = UUID.randomUUID();
        EvidenceSuggestion s = repository.save(pending(tenant, UUID.randomUUID(), "5.2", NOW));
        TransactionTemplate decision = new TransactionTemplate(transactions);
        TransactionTemplate concurrente = new TransactionTemplate(transactions);
        concurrente.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> decision.executeWithoutResult(status -> {
            EvidenceSuggestion acceptee = repository.findById(tenant, s.getId()).orElseThrow();
            // Une autre personne refuse la même suggestion, et sa décision est validée la première.
            concurrente.executeWithoutResult(other -> {
                EvidenceSuggestion refusee = repository.findById(tenant, s.getId()).orElseThrow();
                refusee.refuse(UUID.randomUUID(), NOW, RefusalReason.OUT_OF_SCOPE);
                repository.save(refusee);
            });
            acceptee.acceptAsPartial(UUID.randomUUID(), NOW);
            repository.save(acceptee);
        })).isInstanceOf(SuggestionStateException.class);

        EvidenceSuggestion lue = repository.findById(tenant, s.getId()).orElseThrow();
        assertThat(lue.getStatus()).isEqualTo(SuggestionStatus.REFUSED);
        assertThat(lue.getRefusalReason()).isEqualTo(RefusalReason.OUT_OF_SCOPE);
    }

    @Test
    void une_analyse_sans_proposition_tient_a_la_version_du_document_et_reste_hors_des_suggestions() {
        UUID tenant = UUID.randomUUID();
        UUID evidence = UUID.randomUUID();
        UUID v3 = UUID.randomUUID();
        ClauseKey target = new ClauseKey("iso-14001", "5.2");

        unproposed.record(tenant, evidence, target, v3, NOW);
        unproposed.record(tenant, evidence, target, v3, NOW.plusSeconds(5));

        assertThat(unproposed.exists(tenant, evidence, target, v3)).isTrue();
        assertThat(unproposed.exists(tenant, evidence, target, UUID.randomUUID())).isFalse();
        assertThat(unproposed.exists(UUID.randomUUID(), evidence, target, v3)).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM standard_evidence_unproposed_analyses "
                + "WHERE tenant_id = ?", Integer.class, tenant)).isEqualTo(1);
        assertThat(repository.findByTenant(tenant)).isEmpty();
        assertThat(repository.existsFor(tenant, evidence, target)).isFalse();
    }

    @Test
    void un_refus_sans_motif_est_refuse_par_la_base() {
        UUID tenant = UUID.randomUUID();
        EvidenceSuggestion s = repository.save(pending(tenant, UUID.randomUUID(), "5.2", NOW));
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE standard_evidence_suggestions SET status = 'REFUSED' WHERE id = ?", s.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void une_ecriture_d_un_autre_client_est_refusee() {
        UUID tenant = UUID.randomUUID();
        EvidenceSuggestion s = repository.save(pending(tenant, UUID.randomUUID(), "5.2", NOW));
        EvidenceSuggestion forged = EvidenceSuggestion.rehydrate(s.getId(), UUID.randomUUID(), s.getOrigin(),
                s.getTarget(), s.getAssessment(), s.getStatus(), s.getCreatedAt(), null, null, null);
        assertThatThrownBy(() -> repository.save(forged)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void la_table_porte_tenant_id_pour_l_isolation_par_la_base() {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM information_schema.columns "
                + "WHERE table_name = 'standard_evidence_suggestions' AND column_name = 'tenant_id'", Integer.class);
        assertThat(count).isEqualTo(1);
    }
}
