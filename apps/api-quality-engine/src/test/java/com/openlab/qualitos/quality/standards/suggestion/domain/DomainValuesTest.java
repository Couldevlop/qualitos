package com.openlab.qualitos.quality.standards.suggestion.domain;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DomainValuesTest {

    static final ClauseKey CLAUSE = new ClauseKey("iso-9001", "5.2");

    @Test
    void une_clause_se_designe_par_sa_norme_et_son_code() {
        assertThat(CLAUSE.clauseCode()).isEqualTo("5.2");
        assertThatThrownBy(() -> new ClauseKey(null, "5.2")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ClauseKey(" ", "5.2")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ClauseKey("iso-9001", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ClauseKey("iso-9001", "")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void un_lien_du_catalogue_est_complet() {
        ClauseKey b = new ClauseKey("iso-14001", "5.2");
        assertThat(new CatalogueLink(CLAUSE, b, CatalogueLinkType.EQUIVALENT, 95).type())
                .isEqualTo(CatalogueLinkType.EQUIVALENT);
        assertThatThrownBy(() -> new CatalogueLink(null, b, CatalogueLinkType.EQUIVALENT, 95))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CatalogueLink(CLAUSE, null, CatalogueLinkType.EQUIVALENT, 95))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CatalogueLink(CLAUSE, b, null, 95)).isInstanceOf(IllegalArgumentException.class);
        for (int outOfRange : new int[]{-1, 101}) {
            assertThatThrownBy(() -> new CatalogueLink(CLAUSE, b, CatalogueLinkType.COVERS, outOfRange))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new SuggestionTarget(UUID.randomUUID(), b, CatalogueLinkType.COVERS, outOfRange))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(new SuggestionTarget(UUID.randomUUID(), b, CatalogueLinkType.COVERS, null).linkConfidence()).isNull();
    }

    @Test
    void seul_le_lien_lie_n_ouvre_rien() {
        assertThat(CatalogueLinkType.EQUIVALENT.opensASuggestion()).isTrue();
        assertThat(CatalogueLinkType.COVERS.opensASuggestion()).isTrue();
        assertThat(CatalogueLinkType.RELATED.opensASuggestion()).isFalse();
    }

    @Test
    void une_reference_de_document_est_complete() {
        UUID v = UUID.randomUUID();
        UUID d = UUID.randomUUID();
        assertThat(new DocumentRef(d, "Doc", v, 1, "DRAFT", false, null).title()).isEqualTo("Doc");
        assertThatThrownBy(() -> new DocumentRef(null, "Doc", v, 1, "DRAFT", false, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DocumentRef(d, "Doc", null, 1, "DRAFT", false, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DocumentRef(d, null, v, 1, "DRAFT", false, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DocumentRef(d, " ", v, 1, "DRAFT", false, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void l_origine_et_la_cible_sont_completes() {
        DocumentRef doc = new DocumentRef(UUID.randomUUID(), "Doc", UUID.randomUUID(), 1, "DRAFT", false, null);
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> new SuggestionOrigin(null, id, CLAUSE, doc))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SuggestionOrigin(id, null, CLAUSE, doc))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SuggestionOrigin(id, id, null, doc))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SuggestionOrigin(id, id, CLAUSE, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SuggestionTarget(null, CLAUSE, CatalogueLinkType.COVERS, 80))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SuggestionTarget(id, null, CatalogueLinkType.COVERS, 80))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SuggestionTarget(id, CLAUSE, null, 95))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void une_evaluation_dit_pourquoi_et_cite_son_passage() {
        Assessment ok = new Assessment(SuggestionVerdict.PARTIAL, 50, "j", "passage", null,
                Arrays.asList(" a ", null, "", "b"), true);
        assertThat(ok.missing()).containsExactly("a", "b");
        assertThat(ok.textTruncated()).isTrue();
        assertThat(new Assessment(SuggestionVerdict.FITS, 0, "j", "p", 1, null, false).missing()).isEmpty();
        List<String> none = List.of();
        assertThatThrownBy(() -> new Assessment(null, 50, "j", "p", 1, none, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Assessment(SuggestionVerdict.DOES_NOT_FIT, 50, "j", "p", 1, none, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Assessment(SuggestionVerdict.FITS, -1, "j", "p", 1, none, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Assessment(SuggestionVerdict.FITS, 101, "j", "p", 1, none, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Assessment(SuggestionVerdict.FITS, 50, null, "p", 1, none, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Assessment(SuggestionVerdict.FITS, 50, " ", "p", 1, none, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Assessment(SuggestionVerdict.FITS, 50, "j", null, 1, none, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Assessment(SuggestionVerdict.FITS, 50, "j", "", 1, none, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Assessment(SuggestionVerdict.FITS, 50, "j", "p", 0, none, false))
                .isInstanceOf(IllegalArgumentException.class);
        List<String> blank = List.of(" ");
        assertThatThrownBy(() -> new Assessment(SuggestionVerdict.PARTIAL, 50, "j", "p", 1, blank, false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void un_extrait_tient_dans_son_budget() {
        DocumentExcerpt all = DocumentExcerpt.fit(List.of("abc", "def"), 10);
        assertThat(all.pages()).containsExactly("abc", "def");
        assertThat(all.truncated()).isFalse();

        DocumentExcerpt cut = DocumentExcerpt.fit(Arrays.asList("abcd", null, "efghij"), 6);
        assertThat(cut.pages()).containsExactly("abcd", "", "ef");
        assertThat(cut.truncated()).isTrue();

        DocumentExcerpt full = DocumentExcerpt.fit(List.of("abcd", "efgh"), 4);
        assertThat(full.pages()).containsExactly("abcd");
        assertThat(full.truncated()).isTrue();
    }

    @Test
    void les_exceptions_portent_leur_message() {
        UUID id = UUID.randomUUID();
        assertThat(new SuggestionNotFoundException("Suggestion", id).getMessage()).contains(id.toString());
        assertThat(new SuggestionStateException("x").getMessage()).isEqualTo("x");
    }
}
