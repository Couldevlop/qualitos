package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.standards.AdoptionStatus;
import com.openlab.qualitos.quality.standards.EvidenceType;
import com.openlab.qualitos.quality.standards.ObligationLevel;
import com.openlab.qualitos.quality.standards.StandardStatus;
import com.openlab.qualitos.quality.standards.StandardsDto;
import com.openlab.qualitos.quality.standards.StandardsService;
import com.openlab.qualitos.quality.standards.TenantStandardNotFoundException;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClausePorts;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStateException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StandardsHubAdapterTest {

    static final UUID ADOPTION = UUID.randomUUID();
    static final UUID STANDARD = UUID.randomUUID();
    static final UUID REQ_A = UUID.randomUUID();
    static final UUID REQ_B = UUID.randomUUID();
    static final UUID REQ_OTHER = UUID.randomUUID();
    static final UUID DOCUMENT = UUID.randomUUID();
    static final UUID ACTOR = UUID.randomUUID();

    StandardsService service;
    StandardsHubAdapter adapter;

    static StandardsDto.AdoptionResponse adoption(UUID id, AdoptionStatus status) {
        return new StandardsDto.AdoptionResponse(id, UUID.randomUUID(), STANDARD, "iso-14001",
                "ISO 14001:2015", status, null, null, null, null, null, null, Instant.now(), Instant.now());
    }

    static StandardsDto.RequirementDetail req(UUID id, String code, String text) {
        return new StandardsDto.RequirementDetail(id, code, text, ObligationLevel.MUST, null, null, null, 1);
    }

    static StandardsDto.StandardDetail standard() {
        return standard(true);
    }

    static StandardsDto.StandardDetail standard(boolean aiTextAllowed) {
        return new StandardsDto.StandardDetail(STANDARD, "iso-14001", "ISO 14001", "ISO", "2015", null, "env",
                null, null, true, 36, null, StandardStatus.PUBLISHED, List.of(
                new StandardsDto.SectionDetail(UUID.randomUUID(), "5", "Leadership", null, 1, List.of(
                        new StandardsDto.ClauseDetail(UUID.randomUUID(), "5.2", "Politique environnementale",
                                "La direction établit", 1, List.of(req(REQ_A, "5.2.1", "Engagement"), req(REQ_B, "5.2.2", "Pollution"))),
                        new StandardsDto.ClauseDetail(UUID.randomUUID(), "5.3", "Rôles", null, 2,
                                List.of(req(REQ_OTHER, "5.3", "Rôles")))))), false, false, aiTextAllowed);
    }

    static StandardsDto.EvidenceResponse evidence(UUID id, UUID requirement, EvidenceType type, UUID ref) {
        return new StandardsDto.EvidenceResponse(id, ADOPTION, requirement, "r", type, ref, null, null, ACTOR,
                Instant.now());
    }

    @BeforeEach
    void setUp() {
        service = mock(StandardsService.class);
        adapter = new StandardsHubAdapter(service);
        when(service.getAdoption(ADOPTION)).thenReturn(adoption(ADOPTION, AdoptionStatus.IN_PROGRESS));
        when(service.getStandard(STANDARD)).thenReturn(standard());
    }

    @Test
    void la_preuve_se_retrouve_avec_sa_clause_et_son_document() {
        UUID ev = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        when(service.listEvidence(ADOPTION)).thenReturn(List.of(
                evidence(other, REQ_OTHER, EvidenceType.AUDIT, UUID.randomUUID()),
                evidence(ev, REQ_B, EvidenceType.DOCUMENT, DOCUMENT)));

        SuggestionPorts.SourceEvidenceLookup.SourceEvidence found = adapter.find(ADOPTION, ev).orElseThrow();
        assertThat(found.clause()).isEqualTo(new ClauseKey("iso-14001", "5.2"));
        assertThat(found.requirement()).isEqualTo(new ClauseKey("iso-14001", "5.2.2"));
        assertThat(adapter.find(ADOPTION, other).orElseThrow().requirement())
                .isEqualTo(new ClauseKey("iso-14001", "5.3"));
        assertThat(found.documentId()).isEqualTo(DOCUMENT);
        assertThat(adapter.find(ADOPTION, other).orElseThrow().documentId()).isNull();
        assertThat(adapter.find(ADOPTION, UUID.randomUUID())).isEmpty();
    }

    @Test
    void une_adoption_inconnue_ne_donne_rien() {
        UUID unknown = UUID.randomUUID();
        when(service.getAdoption(unknown)).thenThrow(new TenantStandardNotFoundException(unknown));
        assertThat(adapter.find(unknown, UUID.randomUUID())).isEmpty();
        assertThat(adapter.findClause(unknown, "5.2")).isEmpty();
        assertThatThrownBy(() -> adapter.attach(unknown, "5.2", DOCUMENT, "n", ACTOR))
                .isInstanceOf(SuggestionNotFoundException.class);
    }

    @Test
    void une_exigence_hors_de_l_arbre_ne_designe_aucune_clause() {
        UUID ev = UUID.randomUUID();
        when(service.listEvidence(ADOPTION)).thenReturn(List.of(evidence(ev, UUID.randomUUID(), EvidenceType.DOCUMENT,
                DOCUMENT)));
        assertThat(adapter.find(ADOPTION, ev)).isEmpty();
    }

    @Test
    void seules_les_adoptions_actives_sont_rendues() {
        UUID withdrawn = UUID.randomUUID();
        when(service.listAdoptions(isNull(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                adoption(ADOPTION, AdoptionStatus.CERTIFIED), adoption(withdrawn, AdoptionStatus.WITHDRAWN))));
        assertThat(adapter.activeAdoptions()).containsExactly(
                new SuggestionPorts.StandardsCatalog.Adoption(ADOPTION, "iso-14001", "ISO 14001:2015"));
    }

    @Test
    void le_texte_d_une_clause_porte_ses_exigences() {
        SuggestionPorts.StandardsCatalog.ClauseText text = adapter.findClause(ADOPTION, "5.2").orElseThrow();
        assertThat(text.title()).isEqualTo("Politique environnementale");
        assertThat(text.requirements()).containsExactly("Engagement", "Pollution");
        assertThat(adapter.findClause(ADOPTION, "9.9")).isEmpty();
    }

    @Test
    void un_code_qui_ne_designe_aucune_clause_designe_une_exigence_seule() {
        SuggestionPorts.StandardsCatalog.ClauseText text = adapter.findClause(ADOPTION, "5.2.2").orElseThrow();
        assertThat(text).isEqualTo(new SuggestionPorts.StandardsCatalog.ClauseText("5.2.2",
                "Politique environnementale", null, List.of("Pollution")));

        when(service.listEvidence(ADOPTION)).thenReturn(List.of());
        assertThat(adapter.attach(ADOPTION, "5.2.2", DOCUMENT, "Note", ACTOR)).isEqualTo(1);
        verify(service, times(1)).linkEvidence(ADOPTION, new StandardsDto.LinkEvidenceRequest(
                REQ_B, EvidenceType.DOCUMENT, DOCUMENT, null, "Note", ACTOR));
    }

    @Test
    void le_meme_fichier_deja_lie_est_saute_sans_faire_echouer_l_acceptation() {
        when(service.listEvidence(ADOPTION)).thenReturn(List.of());
        when(service.isSameFileLinked(ADOPTION, REQ_A, DOCUMENT)).thenReturn(true);

        assertThat(adapter.attach(ADOPTION, "5.2", DOCUMENT, "Note", ACTOR)).isEqualTo(1);
        verify(service, times(1)).linkEvidence(ADOPTION, new StandardsDto.LinkEvidenceRequest(
                REQ_B, EvidenceType.DOCUMENT, DOCUMENT, null, "Note", ACTOR));
    }

    @Test
    void un_code_de_clause_et_d_exigence_designe_la_clause() {
        UUID ev = UUID.randomUUID();
        when(service.getStandard(STANDARD)).thenReturn(new StandardsDto.StandardDetail(STANDARD, "iso-14001",
                "ISO 14001", "ISO", "2015", null, "env", null, null, true, 36, null, StandardStatus.PUBLISHED,
                List.of(new StandardsDto.SectionDetail(UUID.randomUUID(), "5", "Leadership", null, 1, List.of(
                        new StandardsDto.ClauseDetail(UUID.randomUUID(), "5.1", "Leadership", null, 1,
                                List.of(req(REQ_OTHER, "5.2", "Homonyme"))),
                        new StandardsDto.ClauseDetail(UUID.randomUUID(), "5.2", "Politique", null, 2,
                                List.of(req(REQ_A, "5.2", "Engagement"), req(REQ_B, "5.2.2", "Pollution")))))),
                false, false, true));
        when(service.listEvidence(ADOPTION)).thenReturn(List.of(evidence(ev, REQ_OTHER, EvidenceType.DOCUMENT,
                DOCUMENT)));
        when(service.computeAlignment(ADOPTION)).thenReturn(new StandardsDto.AlignmentReport(ADOPTION, STANDARD,
                "iso-14001", 33.3, 3, 1, 3, 1, List.of()));

        assertThat(adapter.findClause(ADOPTION, "5.2").orElseThrow().requirements())
                .containsExactly("Engagement", "Pollution");
        assertThat(adapter.find(ADOPTION, ev).orElseThrow().requirement())
                .isEqualTo(new ClauseKey("iso-14001", "5.1"));
        assertThat(adapter.compliance(ADOPTION).uncoveredByCode()).containsEntry("5.2", Set.of(REQ_A, REQ_B));
    }

    @Test
    void la_couverture_reprend_le_calcul_d_alignement() {
        when(service.listEvidence(ADOPTION)).thenReturn(List.of(
                evidence(UUID.randomUUID(), REQ_OTHER, EvidenceType.DOCUMENT, DOCUMENT),
                evidence(UUID.randomUUID(), REQ_A, EvidenceType.DOCUMENT, DOCUMENT)));
        when(service.computeAlignment(ADOPTION)).thenReturn(new StandardsDto.AlignmentReport(ADOPTION, STANDARD,
                "iso-14001", 66.7, 3, 2, 3, 2, List.of(new StandardsDto.SectionAlignment(UUID.randomUUID(), "5",
                "Leadership", 66.7, 3, 2, List.of(
                new StandardsDto.ClauseAlignment(UUID.randomUUID(), "5.2", "Politique", 50, 2, 1),
                new StandardsDto.ClauseAlignment(UUID.randomUUID(), "5.3", "Rôles", 100, 1, 1))))));
        SuggestionPorts.StandardsCatalog.Compliance c = adapter.compliance(ADOPTION);
        assertThat(c.totalRequirements()).isEqualTo(3);
        assertThat(c.coveredRequirements()).isEqualTo(2);
        assertThat(c.uncoveredByCode()).containsEntry("5.2", Set.of(REQ_B)).containsEntry("5.3", Set.of())
                .containsEntry("5.2.1", Set.of()).containsEntry("5.2.2", Set.of(REQ_B));
    }

    @Test
    void accepter_pose_une_preuve_par_exigence_encore_sans_ce_document() {
        when(service.listEvidence(ADOPTION)).thenReturn(List.of(
                evidence(UUID.randomUUID(), REQ_A, EvidenceType.DOCUMENT, DOCUMENT),
                evidence(UUID.randomUUID(), REQ_B, EvidenceType.OTHER, null)));

        int created = adapter.attach(ADOPTION, "5.2", DOCUMENT, "Note", ACTOR);

        assertThat(created).isEqualTo(1);
        ArgumentCaptor<StandardsDto.LinkEvidenceRequest> request =
                ArgumentCaptor.forClass(StandardsDto.LinkEvidenceRequest.class);
        verify(service, times(1)).linkEvidence(eq(ADOPTION), request.capture());
        assertThat(request.getValue()).isEqualTo(new StandardsDto.LinkEvidenceRequest(
                REQ_B, EvidenceType.DOCUMENT, DOCUMENT, null, "Note", ACTOR));
    }

    @Test
    void une_norme_abandonnee_ou_une_clause_disparue_refuse_l_acceptation() {
        when(service.listEvidence(ADOPTION)).thenReturn(List.of());
        assertThatThrownBy(() -> adapter.attach(ADOPTION, "9.9", DOCUMENT, "n", ACTOR))
                .isInstanceOf(SuggestionStateException.class);
        when(service.getAdoption(ADOPTION)).thenReturn(adoption(ADOPTION, AdoptionStatus.WITHDRAWN));
        assertThatThrownBy(() -> adapter.attach(ADOPTION, "5.2", DOCUMENT, "n", ACTOR))
                .isInstanceOf(SuggestionStateException.class);
    }

    @Test
    void les_exigences_de_la_norme_se_lisent_dans_l_ordre_avec_le_titre_de_leur_clause() {
        assertThat(adapter.requirementsOf(ADOPTION)).hasValueSatisfying(norm -> {
            assertThat(norm.aiTextAllowed()).isTrue();
            List<RequirementProposalPorts.Requirement> all = norm.requirements();
            assertThat(all).extracting(r -> r.code() + " " + r.clauseTitle()).containsExactly(
                    "5.2.1 Politique environnementale", "5.2.2 Politique environnementale", "5.3 Rôles");
            assertThat(all.getFirst().id()).isEqualTo(REQ_A);
            assertThat(all.getFirst().text()).isEqualTo("Engagement");
        });
    }

    @Test
    void une_norme_fermee_a_l_IA_ne_donne_le_texte_d_aucune_clause() {
        when(service.getStandard(STANDARD)).thenReturn(standard(false));

        assertThat(adapter.findClause(ADOPTION, "5.2")).isEmpty();
        assertThat(adapter.findClause(ADOPTION, "5.2.2")).isEmpty();
        assertThat(adapter.requirementsOf(ADOPTION).orElseThrow().aiTextAllowed()).isFalse();
    }

    @Test
    void une_exigence_se_situe_dans_sa_clause_et_un_code_rend_ses_exigences() {
        UUID unknown = UUID.randomUUID();
        when(service.getAdoption(unknown)).thenThrow(new TenantStandardNotFoundException(unknown));

        assertThat(adapter.locate(ADOPTION, REQ_A)).contains(new SharedClausePorts.Located(
                new ClauseKey("iso-14001", "5.2"), new ClauseKey("iso-14001", "5.2.1")));
        assertThat(adapter.locate(ADOPTION, UUID.randomUUID())).isEmpty();
        assertThat(adapter.locate(unknown, REQ_A)).isEmpty();
        assertThat(adapter.requirementsUnder(ADOPTION, "5.2"))
                .extracting(RequirementProposalPorts.Requirement::id).containsExactly(REQ_A, REQ_B);
        assertThat(adapter.requirementsUnder(ADOPTION, "9.9")).isEmpty();
        assertThat(adapter.requirementsUnder(unknown, "5.2")).isEmpty();
    }

    @Test
    void une_clause_est_prouvee_par_un_document_quand_toutes_ses_exigences_le_sont() {
        when(service.listEvidence(ADOPTION)).thenReturn(List.of(
                evidence(UUID.randomUUID(), REQ_A, EvidenceType.DOCUMENT, DOCUMENT)));
        assertThat(adapter.isProvenBy(ADOPTION, "5.2", DOCUMENT)).isFalse();
        assertThat(adapter.isProvenBy(ADOPTION, "5.2.1", DOCUMENT)).isTrue();
        assertThat(adapter.isProvenBy(ADOPTION, "9.9", DOCUMENT)).isFalse();

        when(service.isSameFileLinked(ADOPTION, REQ_B, DOCUMENT)).thenReturn(true);
        assertThat(adapter.isProvenBy(ADOPTION, "5.2", DOCUMENT)).isTrue();
    }

    @Test
    void les_exigences_choisies_se_lient_une_fois_chacune() {
        when(service.listEvidence(ADOPTION)).thenReturn(List.of(
                evidence(UUID.randomUUID(), REQ_A, EvidenceType.DOCUMENT, DOCUMENT)));

        assertThat(adapter.link(ADOPTION, List.of(REQ_A, REQ_B, REQ_B), DOCUMENT, "Note", ACTOR)).isEqualTo(1);
        verify(service, times(1)).linkEvidence(eq(ADOPTION), eq(new StandardsDto.LinkEvidenceRequest(
                REQ_B, EvidenceType.DOCUMENT, DOCUMENT, null, "Note", ACTOR)));
    }

    @Test
    void les_exigences_d_une_adoption_inconnue_sont_absentes() {
        UUID unknown = UUID.randomUUID();
        when(service.getAdoption(unknown)).thenThrow(new TenantStandardNotFoundException(unknown));
        assertThat(adapter.requirementsOf(unknown)).isEmpty();
    }
}
