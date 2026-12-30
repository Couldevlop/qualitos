package com.openlab.qualitos.quality.standards.suggestion.application;

import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.NormRequirements;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.Requirement;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.RequirementCatalog;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClausePorts.ClauseReader;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClausePorts.EvidenceLinker;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClausePorts.Located;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClausePorts.ReciprocalMatcher;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClauseService.Origin;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClauseService.SharedClause;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClauseService.SharedClauses;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClauseService.Target;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.CatalogueLinks;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.StandardsCatalog;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.StandardsCatalog.Adoption;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLink;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLinkType;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SharedClauseServiceTest {

    static final UUID QMS = UUID.randomUUID();
    static final UUID EMS = UUID.randomUUID();
    static final UUID AERO = UUID.randomUUID();
    static final UUID DOCUMENT = UUID.randomUUID();
    static final UUID ACTOR = UUID.randomUUID();
    static final ClauseKey Q72 = new ClauseKey("iso-9001", "7.2");
    static final ClauseKey E72 = new ClauseKey("iso-14001", "7.2");
    static final Requirement SKILLS = requirement("7.2", "Compétences");
    static final Requirement ENV_SKILLS = requirement("7.2", "Compétences");
    static final Requirement AERO_SKILLS = requirement("7.2", "Formation aéronautique");

    StandardsCatalog standards = mock(StandardsCatalog.class);
    RequirementCatalog requirements = mock(RequirementCatalog.class);
    ClauseReader clauses = mock(ClauseReader.class);
    CatalogueLinks catalogue = mock(CatalogueLinks.class);
    ReciprocalMatcher matcher = mock(ReciprocalMatcher.class);
    EvidenceLinker linker = mock(EvidenceLinker.class);
    SharedClauseService service = new SharedClauseService(standards, requirements, clauses, catalogue, matcher,
            linker, () -> ACTOR);

    static Requirement requirement(String code, String title) {
        return new Requirement(UUID.randomUUID(), code, title, "L'organisme doit…");
    }

    void norm(UUID adoption, boolean open, Requirement... content) {
        when(requirements.requirementsOf(adoption))
                .thenReturn(Optional.of(new NormRequirements(open, List.of(content))));
    }

    @BeforeEach
    void threeAdoptedNorms() {
        when(standards.activeAdoptions()).thenReturn(List.of(new Adoption(QMS, "iso-9001", "ISO 9001"),
                new Adoption(EMS, "iso-14001", "ISO 14001"), new Adoption(AERO, "as9100", "AS9100")));
        norm(QMS, true, SKILLS);
        norm(EMS, true, ENV_SKILLS);
        norm(AERO, true, AERO_SKILLS);
        when(clauses.locate(QMS, SKILLS.id())).thenReturn(Optional.of(new Located(Q72, Q72)));
        when(clauses.requirementsUnder(EMS, "7.2")).thenReturn(List.of(ENV_SKILLS));
        when(catalogue.linksAmong(any())).thenReturn(List.of(
                new CatalogueLink(Q72, E72, CatalogueLinkType.EQUIVALENT, 100)));
    }

    @Test
    void le_catalogue_repond_sans_l_IA_et_laisse_les_autres_normes_a_comparer() {
        SharedClauses found = service.find(QMS, SKILLS.id());

        assertThat(found.shared()).containsExactly(new SharedClause(EMS, "iso-14001", "ISO 14001", "7.2",
                "Compétences", Origin.CATALOGUE, List.of(ENV_SKILLS)));
        assertThat(found.toCompare()).containsExactly(AERO);
        verifyNoInteractions(matcher, linker);
    }

    @Test
    void une_equivalence_vers_une_clause_absente_de_la_norme_laisse_celle_ci_a_comparer() {
        when(clauses.requirementsUnder(EMS, "7.2")).thenReturn(List.of());

        SharedClauses found = service.find(QMS, SKILLS.id());

        assertThat(found.shared()).isEmpty();
        assertThat(found.toCompare()).containsExactly(EMS, AERO);
    }

    @Test
    void une_norme_fermee_a_l_IA_garde_le_catalogue_et_ne_compare_rien() {
        norm(QMS, false, SKILLS);

        assertThat(service.find(QMS, SKILLS.id()).shared()).hasSize(1);
        assertThat(service.find(QMS, SKILLS.id()).toCompare()).isEmpty();
        assertThat(service.compare(QMS, SKILLS.id(), List.of(AERO))).isEmpty();
        verifyNoInteractions(matcher);
    }

    @Test
    void l_IA_rapproche_une_clause_d_une_autre_norme_et_l_origine_le_dit() {
        when(matcher.match(SKILLS.id(), List.of(SKILLS),
                Map.of(EMS, List.of(ENV_SKILLS), AERO, List.of(AERO_SKILLS))))
                .thenReturn(Map.of(AERO, AERO_SKILLS.id()));

        assertThat(service.compare(QMS, SKILLS.id(), List.of(EMS, AERO, AERO, QMS, UUID.randomUUID())))
                .containsExactly(new SharedClause(AERO, "as9100", "AS9100", "7.2", "Formation aéronautique",
                        Origin.CLOSE_BY_AI, List.of(AERO_SKILLS)));
    }

    @Test
    void le_texte_d_une_norme_fermee_ou_vide_n_est_jamais_envoye() {
        norm(EMS, false, ENV_SKILLS);
        norm(AERO, true);

        assertThat(service.compare(QMS, SKILLS.id(), List.of(EMS, AERO))).isEmpty();
        verifyNoInteractions(matcher);
    }

    @Test
    void une_adoption_ou_une_exigence_inconnue_est_introuvable() {
        UUID unknown = UUID.randomUUID();
        assertThatThrownBy(() -> service.find(QMS, unknown)).isInstanceOf(SuggestionNotFoundException.class);
        assertThatThrownBy(() -> service.compare(QMS, unknown, List.of(EMS)))
                .isInstanceOf(SuggestionNotFoundException.class);
        assertThatThrownBy(() -> service.compare(unknown, SKILLS.id(), List.of(EMS)))
                .isInstanceOf(SuggestionNotFoundException.class);
    }

    @Test
    void la_piece_se_lie_aux_normes_choisies_au_nom_de_la_personne() {
        when(linker.link(EMS, List.of(ENV_SKILLS.id()), DOCUMENT, "Note", ACTOR)).thenReturn(1);
        when(linker.link(AERO, List.of(AERO_SKILLS.id()), DOCUMENT, "Note", ACTOR)).thenReturn(1);

        assertThat(service.link(DOCUMENT, " Note ", List.of(new Target(EMS, List.of(ENV_SKILLS.id())),
                new Target(AERO, List.of(AERO_SKILLS.id()))))).isEqualTo(2);

        service.link(DOCUMENT, "  ", List.of(new Target(EMS, List.of(ENV_SKILLS.id()))));
        service.link(DOCUMENT, null, List.of(new Target(AERO, List.of(AERO_SKILLS.id()))));
        verify(linker).link(EMS, List.of(ENV_SKILLS.id()), DOCUMENT, null, ACTOR);
        verify(linker).link(AERO, List.of(AERO_SKILLS.id()), DOCUMENT, null, ACTOR);
    }
}
