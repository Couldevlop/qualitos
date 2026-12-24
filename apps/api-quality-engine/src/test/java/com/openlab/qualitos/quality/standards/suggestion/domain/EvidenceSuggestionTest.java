package com.openlab.qualitos.quality.standards.suggestion.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EvidenceSuggestionTest {

    static final UUID TENANT = UUID.randomUUID();
    static final UUID ACTOR = UUID.randomUUID();
    static final Instant NOW = Instant.parse("2026-12-18T09:00:00Z");
    static final Instant LATER = Instant.parse("2026-12-18T10:00:00Z");

    static DocumentRef document() {
        return new DocumentRef(UUID.randomUUID(), "Politique qualité", UUID.randomUUID(), 3,
                "PUBLISHED", true, "ab12");
    }

    static SuggestionOrigin origin() {
        return new SuggestionOrigin(UUID.randomUUID(), UUID.randomUUID(),
                new ClauseKey("iso-9001", "5.2"), document());
    }

    static SuggestionTarget target(CatalogueLinkType type) {
        return new SuggestionTarget(UUID.randomUUID(), new ClauseKey("iso-14001", "5.2"), type, 95);
    }

    static Assessment fits() {
        return new Assessment(SuggestionVerdict.FITS, 88, "Couvre l'exigence",
                "Nous nous engageons à améliorer", 1, List.of(), false);
    }

    static Assessment partial() {
        return new Assessment(SuggestionVerdict.PARTIAL, 92, "Il manque l'environnement",
                "Nous nous engageons à améliorer", 1, List.of("Prévention des pollutions"), false);
    }

    static EvidenceSuggestion pending(Assessment a) {
        return EvidenceSuggestion.propose(UUID.randomUUID(), TENANT, origin(),
                target(CatalogueLinkType.EQUIVALENT), a, NOW);
    }

    @Test
    void une_suggestion_nait_en_attente_et_ne_compte_pour_rien() {
        EvidenceSuggestion s = pending(fits());
        assertThat(s.getStatus()).isEqualTo(SuggestionStatus.PENDING);
        assertThat(s.isPending()).isTrue();
        assertThat(s.isProposal()).isTrue();
        assertThat(s.getDecidedBy()).isNull();
        assertThat(s.getDecidedAt()).isNull();
        assertThat(s.getCreatedAt()).isEqualTo(NOW);
        assertThat(s.getTenantId()).isEqualTo(TENANT);
        assertThat(s.getId()).isNotNull();
        assertThat(s.getOrigin().clause().standardCode()).isEqualTo("iso-9001");
        assertThat(s.getTarget().clause().standardCode()).isEqualTo("iso-14001");
        assertThat(s.getAssessment().verdict()).isEqualTo(SuggestionVerdict.FITS);
        assertThat(s.getRefusalReason()).isNull();
    }

    @Test
    void un_verdict_convient_s_accepte() {
        EvidenceSuggestion s = pending(fits());
        s.accept(ACTOR, LATER);
        assertThat(s.getStatus()).isEqualTo(SuggestionStatus.ACCEPTED);
        assertThat(s.getDecidedBy()).isEqualTo(ACTOR);
        assertThat(s.getDecidedAt()).isEqualTo(LATER);
        assertThat(s.isPending()).isFalse();
    }

    @Test
    void un_verdict_partiel_ne_s_accepte_que_comme_partiel() {
        EvidenceSuggestion s = pending(partial());
        assertThatThrownBy(() -> s.accept(ACTOR, LATER)).isInstanceOf(SuggestionStateException.class);
        s.acceptAsPartial(ACTOR, LATER);
        assertThat(s.getStatus()).isEqualTo(SuggestionStatus.ACCEPTED_PARTIAL);
    }

    @Test
    void un_verdict_convient_peut_aussi_s_accepter_comme_partiel() {
        EvidenceSuggestion s = pending(fits());
        s.acceptAsPartial(ACTOR, LATER);
        assertThat(s.getStatus()).isEqualTo(SuggestionStatus.ACCEPTED_PARTIAL);
    }

    @Test
    void un_refus_porte_son_motif() {
        EvidenceSuggestion s = pending(fits());
        assertThatThrownBy(() -> s.refuse(ACTOR, LATER, null)).isInstanceOf(SuggestionStateException.class);
        s.refuse(ACTOR, LATER, RefusalReason.OUT_OF_SCOPE);
        assertThat(s.getStatus()).isEqualTo(SuggestionStatus.REFUSED);
        assertThat(s.getRefusalReason()).isEqualTo(RefusalReason.OUT_OF_SCOPE);
    }

    @Test
    void une_decision_ne_se_prend_qu_une_fois() {
        EvidenceSuggestion s = pending(fits());
        s.accept(ACTOR, LATER);
        assertThatThrownBy(() -> s.accept(ACTOR, LATER)).isInstanceOf(SuggestionStateException.class);
        assertThatThrownBy(() -> s.acceptAsPartial(ACTOR, LATER)).isInstanceOf(SuggestionStateException.class);
        assertThatThrownBy(() -> s.refuse(ACTOR, LATER, RefusalReason.OTHER))
                .isInstanceOf(SuggestionStateException.class);
    }

    @Test
    void une_decision_a_un_auteur_et_une_date() {
        assertThatThrownBy(() -> pending(fits()).accept(null, LATER)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> pending(fits()).accept(ACTOR, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void seuls_equivalente_et_couvre_ouvrent_une_suggestion() {
        assertThatThrownBy(() -> EvidenceSuggestion.propose(UUID.randomUUID(), TENANT, origin(),
                target(CatalogueLinkType.RELATED), fits(), NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThat(EvidenceSuggestion.propose(UUID.randomUUID(), TENANT, origin(),
                target(CatalogueLinkType.COVERS), fits(), NOW).isPending()).isTrue();
    }

    @Test
    void une_suggestion_porte_le_verdict_de_l_ia() {
        assertThatThrownBy(() -> EvidenceSuggestion.propose(UUID.randomUUID(), TENANT, origin(),
                target(CatalogueLinkType.EQUIVALENT), null, NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void un_lien_lie_est_consigne_sans_etre_propose() {
        EvidenceSuggestion weak = EvidenceSuggestion.tooWeak(UUID.randomUUID(), TENANT, origin(),
                target(CatalogueLinkType.RELATED), NOW);
        assertThat(weak.getStatus()).isEqualTo(SuggestionStatus.NOT_PROPOSED);
        assertThat(weak.isProposal()).isFalse();
        assertThat(weak.getAssessment()).isNull();
        assertThatThrownBy(() -> weak.refuse(ACTOR, LATER, RefusalReason.OTHER))
                .isInstanceOf(SuggestionStateException.class);
        assertThatThrownBy(() -> EvidenceSuggestion.tooWeak(UUID.randomUUID(), TENANT, origin(),
                target(CatalogueLinkType.EQUIVALENT), NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void une_suggestion_vise_une_autre_norme() {
        SuggestionTarget sameNorm = new SuggestionTarget(UUID.randomUUID(), new ClauseKey("iso-9001", "7.5"),
                CatalogueLinkType.EQUIVALENT, 95);
        assertThatThrownBy(() -> EvidenceSuggestion.propose(UUID.randomUUID(), TENANT, origin(),
                sameNorm, fits(), NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void une_reconstitution_reprend_l_etat() {
        EvidenceSuggestion s = EvidenceSuggestion.rehydrate(UUID.randomUUID(), TENANT, origin(),
                target(CatalogueLinkType.EQUIVALENT), fits(), SuggestionStatus.REFUSED, NOW, ACTOR, LATER,
                RefusalReason.INSUFFICIENT_CONTENT);
        assertThat(s.getStatus()).isEqualTo(SuggestionStatus.REFUSED);
        assertThat(s.getRefusalReason()).isEqualTo(RefusalReason.INSUFFICIENT_CONTENT);
        SuggestionTarget t = target(CatalogueLinkType.EQUIVALENT);
        SuggestionOrigin o = origin();
        Assessment a = fits();
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> EvidenceSuggestion.rehydrate(null, TENANT, o, t, a,
                SuggestionStatus.PENDING, NOW, null, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceSuggestion.rehydrate(id, null, o, t, a,
                SuggestionStatus.PENDING, NOW, null, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceSuggestion.rehydrate(id, TENANT, null, t, a,
                SuggestionStatus.PENDING, NOW, null, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceSuggestion.rehydrate(id, TENANT, o, null, a,
                SuggestionStatus.PENDING, NOW, null, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceSuggestion.rehydrate(id, TENANT, o, t, a,
                null, NOW, null, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceSuggestion.rehydrate(id, TENANT, o, t, a,
                SuggestionStatus.PENDING, null, null, null, null)).isInstanceOf(IllegalArgumentException.class);
    }
}
