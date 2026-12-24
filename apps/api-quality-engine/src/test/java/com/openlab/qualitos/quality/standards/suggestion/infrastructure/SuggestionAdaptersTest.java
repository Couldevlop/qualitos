package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.auditlog.ActorType;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.ims.domain.model.ClauseMapping;
import com.openlab.qualitos.quality.ims.domain.model.ClauseRef;
import com.openlab.qualitos.quality.ims.domain.model.RelationType;
import com.openlab.qualitos.quality.ims.domain.port.ClauseMappingRepository;
import com.openlab.qualitos.quality.standards.suggestion.application.EvidenceSuggestionService;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts;
import com.openlab.qualitos.quality.standards.suggestion.domain.Assessment;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLink;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLinkType;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import com.openlab.qualitos.quality.standards.suggestion.domain.DocumentRef;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestion;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestionRepository;
import com.openlab.qualitos.quality.standards.suggestion.domain.RefusalReason;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionOrigin;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStateException;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionTarget;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionVerdict;
import com.openlab.qualitos.quality.standards.suggestion.domain.UnproposedAnalysisRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SuggestionAdaptersTest {

    static final UUID TENANT = UUID.randomUUID();
    static final UUID ACTOR = UUID.randomUUID();
    static final Instant NOW = Instant.parse("2026-12-18T09:00:00Z");

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    static EvidenceSuggestion pending() {
        return EvidenceSuggestion.propose(UUID.randomUUID(), TENANT,
                new SuggestionOrigin(UUID.randomUUID(), UUID.randomUUID(), new ClauseKey("iso-9001", "5.2"),
                        new DocumentRef(UUID.randomUUID(), "Politique", UUID.randomUUID(), 3, "PUBLISHED", true, "h")),
                new SuggestionTarget(UUID.randomUUID(), new ClauseKey("iso-14001", "5.2"), CatalogueLinkType.EQUIVALENT, 95),
                new Assessment(SuggestionVerdict.PARTIAL, 92, "j", "passage", 1, List.of("m"), false), NOW);
    }

    @Test
    void le_catalogue_ecarte_les_liens_cite() {
        ClauseMappingRepository mappings = mock(ClauseMappingRepository.class);
        ClauseRef q = new ClauseRef("iso-9001", "5.2");
        ClauseRef e = new ClauseRef("iso-14001", "5.2");
        when(mappings.findMappingsBetween(List.of("iso-9001"))).thenReturn(List.of(
                new ClauseMapping(q, e, RelationType.EQUIVALENT, 95, null),
                new ClauseMapping(q, new ClauseRef("iso-14001", "6.1"), RelationType.COVERS, 80, null),
                new ClauseMapping(q, new ClauseRef("iso-14001", "7.1"), RelationType.RELATED, 60, null),
                new ClauseMapping(q, new ClauseRef("iso-14001", "7.5"), RelationType.REFERENCES, 50, null)));
        CatalogueLinksAdapter adapter = new CatalogueLinksAdapter(mappings);

        assertThat(adapter.linksAmong(Set.of("iso-9001"))).extracting(CatalogueLink::type)
                .containsExactly(CatalogueLinkType.EQUIVALENT, CatalogueLinkType.COVERS, CatalogueLinkType.RELATED);
        assertThat(adapter.linksAmong(Set.of("iso-9001"))).extracting(CatalogueLink::confidence)
                .containsExactly(95, 80, 60);
        assertThat(adapter.linksAmong(Set.of())).isEmpty();
    }

    @Test
    void le_journal_dit_qui_quand_motif_et_version() throws Exception {
        AuditEventService events = mock(AuditEventService.class);
        AuditLogSuggestionTrail trail = new AuditLogSuggestionTrail(events, new ObjectMapper());
        EvidenceSuggestion s = pending();
        s.refuse(ACTOR, NOW, RefusalReason.OUT_OF_SCOPE);

        trail.recordDecision(s, 0);

        ArgumentCaptor<AuditEventDto.RecordEventRequest> req = ArgumentCaptor.forClass(AuditEventDto.RecordEventRequest.class);
        verify(events).recordForTenant(eq(TENANT), req.capture());
        AuditEventDto.RecordEventRequest r = req.getValue();
        assertThat(r.action()).isEqualTo("standards.evidence-suggestion.refused");
        assertThat(r.resourceType()).isEqualTo("standard-evidence-suggestion");
        assertThat(r.actorType()).isEqualTo(ActorType.USER);
        assertThat(r.actorUserId()).isEqualTo(ACTOR);
        assertThat(r.occurredAt()).isEqualTo(NOW);
        assertThat(r.resourceId()).isEqualTo(s.getId());
        var payload = new ObjectMapper().readTree(r.payloadJson());
        assertThat(payload.get("refusalReason").asText()).isEqualTo("OUT_OF_SCOPE");
        assertThat(payload.get("documentVersionNumber").asInt()).isEqualTo(3);
        assertThat(payload.get("target").asText()).isEqualTo("iso-14001 5.2");
        assertThat(payload.get("linkConfidence").asInt()).isEqualTo(95);
        assertThat(payload.get("confidence").asInt()).isEqualTo(92);
        assertThat(r.summary()).contains("refused", "(v3)");
    }

    @Test
    void le_journal_nomme_chaque_acceptation() {
        AuditEventService events = mock(AuditEventService.class);
        AuditLogSuggestionTrail trail = new AuditLogSuggestionTrail(events, new ObjectMapper());
        EvidenceSuggestion partial = pending();
        partial.acceptAsPartial(ACTOR, NOW);
        trail.recordDecision(partial, 2);
        ArgumentCaptor<AuditEventDto.RecordEventRequest> req = ArgumentCaptor.forClass(AuditEventDto.RecordEventRequest.class);
        verify(events).recordForTenant(eq(TENANT), req.capture());
        assertThat(req.getValue().action()).isEqualTo("standards.evidence-suggestion.accepted-partial");
        assertThat(req.getValue().payloadJson()).contains("\"evidenceCreated\":2");

        EvidenceSuggestion fits = EvidenceSuggestion.rehydrate(UUID.randomUUID(), TENANT, partial.getOrigin(),
                partial.getTarget(), new Assessment(SuggestionVerdict.FITS, 80, "j", "p", null, List.of(), false),
                com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStatus.ACCEPTED, NOW, ACTOR, NOW, null);
        trail.recordDecision(fits, 1);
        assertThatThrownBy(() -> trail.recordDecision(pending(), 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void la_liste_de_ce_qui_manque_se_relit_et_refuse_un_contenu_corrompu() throws Exception {
        ObjectMapper json = new ObjectMapper();
        assertThat(EvidenceSuggestionMapper.read(null, json)).isEmpty();
        assertThat(EvidenceSuggestionMapper.read("  ", json)).isEmpty();
        assertThat(EvidenceSuggestionMapper.read(EvidenceSuggestionMapper.write(List.of("a", "b"), json), json))
                .containsExactly("a", "b");
        assertThatThrownBy(() -> EvidenceSuggestionMapper.read("pas du json", json))
                .isInstanceOf(IllegalStateException.class);

        ObjectMapper broken = mock(ObjectMapper.class);
        when(broken.writeValueAsString(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new com.fasterxml.jackson.core.JsonGenerationException("ko", (com.fasterxml.jackson.core.JsonGenerator) null));
        assertThatThrownBy(() -> EvidenceSuggestionMapper.write(List.of("a"), broken))
                .isInstanceOf(IllegalStateException.class);
        EvidenceSuggestion s = pending();
        s.acceptAsPartial(ACTOR, NOW);
        AuditLogSuggestionTrail trail = new AuditLogSuggestionTrail(mock(AuditEventService.class), broken);
        assertThatThrownBy(() -> trail.recordDecision(s, 1)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void une_decision_devancee_par_une_autre_est_un_conflit_d_etat() {
        EvidenceSuggestionJpaRepository jpa = mock(EvidenceSuggestionJpaRepository.class);
        EvidenceSuggestion s = pending();
        when(jpa.findById(s.getId())).thenReturn(Optional.empty());
        when(jpa.saveAndFlush(any())).thenThrow(
                new ObjectOptimisticLockingFailureException(EvidenceSuggestionJpaEntity.class, s.getId()));
        EvidenceSuggestionRepositoryAdapter adapter = new EvidenceSuggestionRepositoryAdapter(jpa, new ObjectMapper());

        assertThatThrownBy(() -> adapter.save(s)).isInstanceOf(SuggestionStateException.class)
                .hasMessageContaining("entre-temps");
    }

    @Test
    void une_analyse_sans_proposition_se_consigne_une_fois_meme_en_concurrence() {
        UnproposedAnalysisJpaRepository jpa = mock(UnproposedAnalysisJpaRepository.class);
        UnproposedAnalysisRepositoryAdapter adapter = new UnproposedAnalysisRepositoryAdapter(jpa);
        UUID evidence = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        ClauseKey target = new ClauseKey("iso-14001", "5.2");

        when(jpa.existsByTenantIdAndSourceEvidenceIdAndTargetStandardCodeAndTargetClauseCodeAndDocumentVersionId(
                TENANT, evidence, "iso-14001", "5.2", version)).thenReturn(true);
        adapter.record(TENANT, evidence, target, version, NOW);
        verify(jpa, never()).saveAndFlush(any());

        UUID other = UUID.randomUUID();
        when(jpa.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk_evidence_unproposed_analysis"));
        adapter.record(TENANT, evidence, target, other, NOW);
        ArgumentCaptor<UnproposedAnalysisJpaEntity> row = ArgumentCaptor.forClass(UnproposedAnalysisJpaEntity.class);
        verify(jpa).saveAndFlush(row.capture());
        assertThat(row.getValue().getId()).isNotNull();
        assertThat(row.getValue().getTenantId()).isEqualTo(TENANT);
        assertThat(row.getValue().getSourceEvidenceId()).isEqualTo(evidence);
        assertThat(row.getValue().getTargetStandardCode()).isEqualTo("iso-14001");
        assertThat(row.getValue().getDocumentVersionId()).isEqualTo(other);
        assertThat(row.getValue().getTargetClauseCode()).isEqualTo("5.2");
        assertThat(row.getValue().getAnalyzedAt()).isEqualTo(NOW);
    }

    @Test
    void le_client_vient_du_contexte_du_jeton() {
        SuggestionContextProviders providers = new SuggestionContextProviders();
        SuggestionPorts.TenantProvider tenants = providers.suggestionTenantProvider();
        assertThat(providers.suggestionActorProvider()).isNotNull();
        assertThatThrownBy(tenants::requireTenantId).isInstanceOf(MissingTenantContextException.class);
        TenantContext.setTenantId(TENANT.toString());
        assertThat(tenants.requireTenantId()).isEqualTo(TENANT);
    }

    @Test
    void le_cas_d_usage_se_construit_a_partir_de_ses_adaptateurs() {
        EvidenceSuggestionService service = new EvidenceSuggestionBeanConfiguration().evidenceSuggestionService(
                mock(EvidenceSuggestionRepository.class), mock(UnproposedAnalysisRepository.class),
                mock(StandardsHubAdapter.class),
                mock(SuggestionPorts.CatalogueLinks.class), mock(SuggestionPorts.DocumentContentReader.class),
                mock(SuggestionPorts.EvidenceAssessor.class), mock(SuggestionPorts.AuditTrail.class),
                () -> TENANT, () -> ACTOR, Clock.systemUTC());
        assertThat(service).isNotNull();
    }
}
