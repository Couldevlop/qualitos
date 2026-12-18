package com.openlab.qualitos.quality.standards.suggestion.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CandidateSelectionTest {

    static final ClauseKey Q52 = new ClauseKey("iso-9001", "5.2");
    static final ClauseKey E52 = new ClauseKey("iso-14001", "5.2");
    static final ClauseKey S52 = new ClauseKey("iso-45001", "5.2");
    static final ClauseKey S61 = new ClauseKey("iso-45001", "6.1");
    static final ClauseKey C52 = new ClauseKey("iso-22301", "5.2");
    static final Set<String> ADOPTED = Set.of("iso-9001", "iso-14001", "iso-45001");

    @Test
    void equivalente_et_couvre_sont_proposables_liee_est_trop_faible() {
        CandidateSelection.Result r = CandidateSelection.select(Q52, List.of(
                new CatalogueLink(Q52, E52, CatalogueLinkType.EQUIVALENT),
                new CatalogueLink(Q52, S52, CatalogueLinkType.COVERS),
                new CatalogueLink(Q52, S61, CatalogueLinkType.RELATED)), ADOPTED);
        assertThat(r.proposable()).containsExactly(
                new Candidate(E52, CatalogueLinkType.EQUIVALENT), new Candidate(S52, CatalogueLinkType.COVERS));
        assertThat(r.tooWeak()).containsExactly(new Candidate(S61, CatalogueLinkType.RELATED));
    }

    @Test
    void une_norme_non_adoptee_n_est_jamais_candidate() {
        CandidateSelection.Result r = CandidateSelection.select(Q52, List.of(
                new CatalogueLink(Q52, C52, CatalogueLinkType.EQUIVALENT)), ADOPTED);
        assertThat(r.proposable()).isEmpty();
        assertThat(r.tooWeak()).isEmpty();
    }

    @Test
    void equivalente_et_liee_valent_dans_les_deux_sens_couvre_non() {
        CandidateSelection.Result r = CandidateSelection.select(Q52, List.of(
                new CatalogueLink(E52, Q52, CatalogueLinkType.EQUIVALENT),
                new CatalogueLink(S52, Q52, CatalogueLinkType.COVERS),
                new CatalogueLink(S61, Q52, CatalogueLinkType.RELATED)), ADOPTED);
        assertThat(r.proposable()).containsExactly(new Candidate(E52, CatalogueLinkType.EQUIVALENT));
        assertThat(r.tooWeak()).containsExactly(new Candidate(S61, CatalogueLinkType.RELATED));
    }

    @Test
    void le_lien_le_plus_fort_l_emporte_et_les_liens_etrangers_sont_ignores() {
        ClauseKey other = new ClauseKey("iso-9001", "7.5");
        CandidateSelection.Result r = CandidateSelection.select(Q52, List.of(
                new CatalogueLink(Q52, E52, CatalogueLinkType.RELATED),
                new CatalogueLink(E52, Q52, CatalogueLinkType.EQUIVALENT),
                new CatalogueLink(other, S52, CatalogueLinkType.EQUIVALENT),
                new CatalogueLink(Q52, new ClauseKey("iso-9001", "5.3"), CatalogueLinkType.EQUIVALENT)), ADOPTED);
        assertThat(r.proposable()).containsExactly(new Candidate(E52, CatalogueLinkType.EQUIVALENT));
        assertThat(r.tooWeak()).isEmpty();
    }

    @Test
    void un_lien_fort_n_est_pas_degrade_par_un_lien_faible() {
        CandidateSelection.Result r = CandidateSelection.select(Q52, List.of(
                new CatalogueLink(Q52, E52, CatalogueLinkType.COVERS),
                new CatalogueLink(E52, Q52, CatalogueLinkType.RELATED)), ADOPTED);
        assertThat(r.proposable()).containsExactly(new Candidate(E52, CatalogueLinkType.COVERS));
    }
}
