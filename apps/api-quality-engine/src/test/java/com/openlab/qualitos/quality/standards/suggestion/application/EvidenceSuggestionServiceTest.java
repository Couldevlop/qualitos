package com.openlab.qualitos.quality.standards.suggestion.application;

import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisOutcome;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.DocumentContentReader.DocumentContent;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.EvidenceAssessor;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.EvidenceAssessor.Outcome;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.EvidenceAssessor.RawAssessment;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.SourceEvidenceLookup.SourceEvidence;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.StandardsCatalog;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLink;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLinkType;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import com.openlab.qualitos.quality.standards.suggestion.domain.DocumentExcerpt;
import com.openlab.qualitos.quality.standards.suggestion.domain.DocumentRef;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestion;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestionRepository;
import com.openlab.qualitos.quality.standards.suggestion.domain.RefusalReason;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStateException;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStatus;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionVerdict;
import com.openlab.qualitos.quality.standards.suggestion.domain.UnproposedAnalysisRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Le cas d'usage, ports simulés, sans contexte Spring. */
class EvidenceSuggestionServiceTest {

    static final UUID TENANT = UUID.randomUUID();
    static final UUID ACTOR = UUID.randomUUID();
    static final Instant NOW = Instant.parse("2026-12-18T09:00:00Z");
    static final UUID QMS = UUID.randomUUID();
    static final UUID EMS = UUID.randomUUID();
    static final UUID OHS = UUID.randomUUID();
    static final UUID EVIDENCE = UUID.randomUUID();
    static final UUID DOCUMENT = UUID.randomUUID();
    static final ClauseKey Q52 = new ClauseKey("iso-9001", "5.2");
    static final ClauseKey Q521 = new ClauseKey("iso-9001", "5.2.1");
    static final ClauseKey E521 = new ClauseKey("iso-14001", "5.2.1");
    static final ClauseKey E52 = new ClauseKey("iso-14001", "5.2");
    static final ClauseKey S52 = new ClauseKey("iso-45001", "5.2");
    static final ClauseKey S61 = new ClauseKey("iso-45001", "6.1");
    static final String PAGE1 = "Politique qualité. Nous nous engageons à améliorer en continu l'efficacité "
            + "de notre système de management.";
    static final String PAGE2 = "La santé et la sécurité des travailleurs sont protégées sur chaque site.";

    InMemoryRepository repository;
    InMemoryUnproposed unproposed;
    RuntimeException outage;
    boolean conclusive;
    Map<UUID, SourceEvidence> evidence;
    FakeCatalog standards;
    List<CatalogueLink> links;
    Optional<DocumentContent> content;
    List<RawAssessment> answers;
    List<EvidenceAssessor.Request> requests;
    boolean truncated;
    List<String> attached;
    List<String> audited;
    EvidenceSuggestionService service;

    @BeforeEach
    void setUp() {
        repository = new InMemoryRepository();
        unproposed = new InMemoryUnproposed();
        outage = null;
        conclusive = true;
        evidence = new HashMap<>();
        evidence.put(EVIDENCE, new SourceEvidence(EVIDENCE, QMS, Q52, Q521, DOCUMENT));
        standards = new FakeCatalog();
        links = new ArrayList<>(List.of(
                new CatalogueLink(Q52, E52, CatalogueLinkType.EQUIVALENT, 95),
                new CatalogueLink(Q52, S52, CatalogueLinkType.COVERS, 80),
                new CatalogueLink(Q52, S61, CatalogueLinkType.RELATED, 60)));
        content = Optional.of(new DocumentContent(new DocumentRef(DOCUMENT, "Politique qualité v3.2",
                UUID.randomUUID(), 3, "PUBLISHED", true, "hash"), List.of(PAGE1, PAGE2), true));
        answers = new ArrayList<>();
        requests = new ArrayList<>();
        attached = new ArrayList<>();
        audited = new ArrayList<>();
        truncated = false;
        service = new EvidenceSuggestionService(repository, unproposed,
                (adoption, id) -> Optional.ofNullable(evidence.get(id)).filter(e -> e.adoptionId().equals(adoption)),
                standards,
                codes -> links.stream().filter(l -> codes.contains(l.source().standardCode())
                        && codes.contains(l.target().standardCode())).toList(),
                id -> content,
                request -> {
                    requests.add(request);
                    if (outage != null) {
                        throw outage;
                    }
                    return new Outcome(new DocumentExcerpt(request.pages(), truncated), answers, conclusive);
                },
                (adoption, clause, document, note, actor) -> {
                    attached.add(adoption + "|" + clause + "|" + document + "|" + note + "|" + actor);
                    return 2;
                },
                (decided, created) -> audited.add(decided.getStatus() + ":" + created),
                () -> TENANT,
                () -> ACTOR,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    static RawAssessment answer(String key, SuggestionVerdict verdict, String passage, String... missing) {
        return new RawAssessment(key, verdict, 90, "Parce que", passage, List.of(missing));
    }

    // ------------------------------------------------------------------ analyse

    @Test
    void propose_sur_les_liens_forts_et_consigne_le_lien_faible() {
        answers.add(answer("C1", SuggestionVerdict.PARTIAL, "Nous nous engageons à améliorer en continu",
                "Prévention des pollutions"));
        answers.add(answer("C2", SuggestionVerdict.FITS, "travailleurs sont protégées sur chaque site"));

        SuggestionDto.AnalysisResult r = service.analyze(QMS, EVIDENCE);

        assertThat(r.outcome()).isEqualTo(AnalysisOutcome.PROPOSED);
        assertThat(r.proposed()).isEqualTo(2);
        assertThat(r.tooWeak()).isEqualTo(1);
        EvidenceAssessor.Request request = requests.get(0);
        assertThat(request.candidates()).extracting(EvidenceAssessor.CandidateClause::clause)
                .containsExactly(E52, S52);
        assertThat(request.sourceText()).isNotNull();
        assertThat(request.documentTitle()).isEqualTo("Politique qualité v3.2");

        EvidenceSuggestion env = repository.byTarget(E52);
        assertThat(env.getStatus()).isEqualTo(SuggestionStatus.PENDING);
        assertThat(env.getAssessment().passagePage()).isEqualTo(1);
        assertThat(env.getTarget().adoptionId()).isEqualTo(EMS);
        assertThat(repository.byTarget(S52).getAssessment().passagePage()).isEqualTo(2);
        assertThat(env.getTarget().linkConfidence()).isEqualTo(95);
        assertThat(repository.byTarget(S52).getTarget().linkConfidence()).isEqualTo(80);
        assertThat(repository.byTarget(S61).getTarget().linkConfidence()).isEqualTo(60);
        assertThat(repository.byTarget(S61).getStatus()).isEqualTo(SuggestionStatus.NOT_PROPOSED);
    }

    @Test
    void une_clause_deja_prouvee_par_cette_piece_n_est_pas_soumise_a_l_IA() {
        standards.proven.add(EMS + "5.2" + DOCUMENT);

        service.analyze(QMS, EVIDENCE);

        assertThat(requests.getFirst().candidates()).extracting(EvidenceAssessor.CandidateClause::clause)
                .containsExactly(S52);
    }

    @Test
    void une_seconde_analyse_ne_repropose_rien() {
        answers.add(answer("C1", SuggestionVerdict.FITS, "Nous nous engageons à améliorer en continu"));
        answers.add(answer("C2", SuggestionVerdict.FITS, "travailleurs sont protégées sur chaque site"));
        service.analyze(QMS, EVIDENCE);
        int before = repository.store.size();

        SuggestionDto.AnalysisResult again = service.analyze(QMS, EVIDENCE);

        assertThat(again.outcome()).isEqualTo(AnalysisOutcome.NO_CANDIDATE);
        assertThat(repository.store).hasSize(before);
        assertThat(requests).hasSize(1);
    }

    @Test
    void une_analyse_sans_proposition_ne_resollicite_pas_l_ia_sur_la_meme_version() {
        answers.add(answer("C1", SuggestionVerdict.DOES_NOT_FIT, "Nous nous engageons à améliorer en continu"));
        answers.add(answer("C2", SuggestionVerdict.DOES_NOT_FIT, "travailleurs sont protégées sur chaque site"));

        SuggestionDto.AnalysisResult first = service.analyze(QMS, EVIDENCE);
        SuggestionDto.AnalysisResult again = service.analyze(QMS, EVIDENCE);

        assertThat(first.outcome()).isEqualTo(AnalysisOutcome.NOTHING_TO_PROPOSE);
        assertThat(again.outcome()).isEqualTo(AnalysisOutcome.NOTHING_TO_PROPOSE);
        assertThat(requests).as("l'IA n'est sollicitée qu'une fois").hasSize(1);
        UUID version = content.get().ref().versionId();
        assertThat(unproposed.keys).containsExactlyInAnyOrder(
                InMemoryUnproposed.key(TENANT, EVIDENCE, E52, version),
                InMemoryUnproposed.key(TENANT, EVIDENCE, S52, version));
        // « Ne convient pas » n'est ni une suggestion, ni un compte, ni un filtre de l'écran.
        assertThat(repository.store.values()).extracting(EvidenceSuggestion::getStatus)
                .containsExactly(SuggestionStatus.NOT_PROPOSED);
        SuggestionDto.Overview overview = service.overview(null);
        assertThat(overview.pending()).isEmpty();
        assertThat(overview.refused()).isEmpty();
        assertThat(overview.validated()).isEmpty();
        assertThat(overview.counters()).isEqualTo(new SuggestionDto.Counters(0, 0, 0));
        assertThat(overview.targetStandards()).containsExactly("iso-45001");
        assertThat(overview.compliance().pendingPoints()).isZero();
    }

    @Test
    void une_nouvelle_version_du_document_se_reanalyse() {
        answers.add(answer("C1", SuggestionVerdict.DOES_NOT_FIT, "Nous nous engageons à améliorer en continu"));
        service.analyze(QMS, EVIDENCE);
        DocumentRef v4 = new DocumentRef(DOCUMENT, "Politique qualité v4", UUID.randomUUID(), 4, "PUBLISHED",
                true, "hash4");
        content = Optional.of(new DocumentContent(v4, List.of(PAGE1, PAGE2), true));

        service.analyze(QMS, EVIDENCE);

        assertThat(requests).hasSize(2);
        assertThat(requests.get(1).candidates()).extracting(EvidenceAssessor.CandidateClause::clause)
                .containsExactly(E52, S52);
    }

    @Test
    void seul_ce_qui_n_a_rien_donne_est_consigne_et_une_panne_ne_consigne_rien() {
        answers.add(answer("C1", SuggestionVerdict.DOES_NOT_FIT, "Nous nous engageons à améliorer en continu"));
        answers.add(answer("C2", SuggestionVerdict.FITS, "travailleurs sont protégées sur chaque site"));
        service.analyze(QMS, EVIDENCE);
        UUID version = content.get().ref().versionId();
        assertThat(unproposed.keys).containsExactly(InMemoryUnproposed.key(TENANT, EVIDENCE, E52, version));

        content = Optional.of(new DocumentContent(new DocumentRef(DOCUMENT, "Politique qualité v5",
                UUID.randomUUID(), 5, "PUBLISHED", true, "hash5"), List.of(PAGE1, PAGE2), true));
        outage = new IllegalStateException("passerelle IA indisponible");
        assertThatThrownBy(() -> service.analyze(QMS, EVIDENCE)).isSameAs(outage);
        assertThat(unproposed.keys).hasSize(1);
    }

    @Test
    void une_reponse_non_concluante_laisse_la_version_a_analyser() {
        conclusive = false;
        service.analyze(QMS, EVIDENCE);
        assertThat(unproposed.keys).isEmpty();

        conclusive = true;
        service.analyze(QMS, EVIDENCE);
        assertThat(requests).hasSize(2);
        assertThat(unproposed.keys).hasSize(2);
    }

    @Test
    void une_citation_introuvable_laisse_la_clause_a_analyser() {
        answers.add(answer("C1", SuggestionVerdict.DOES_NOT_FIT, "Nous nous engageons à améliorer en continu"));
        answers.add(answer("C2", SuggestionVerdict.FITS, "Une citation qui n'est nulle part dans le document"));
        assertThat(service.analyze(QMS, EVIDENCE).outcome()).isEqualTo(AnalysisOutcome.NOTHING_TO_PROPOSE);
        assertThat(unproposed.keys).containsExactly(
                InMemoryUnproposed.key(TENANT, EVIDENCE, E52, content.get().ref().versionId()));

        answers.clear();
        answers.add(answer("C1", SuggestionVerdict.FITS, "travailleurs sont protégées sur chaque site"));
        assertThat(service.analyze(QMS, EVIDENCE).proposed()).isEqualTo(1);
        assertThat(requests.get(1).candidates()).extracting(EvidenceAssessor.CandidateClause::clause)
                .containsExactly(S52);
    }

    @Test
    void la_reference_ajoutee_par_l_ia_n_ecarte_pas_la_suggestion_et_n_est_pas_montree() {
        answers.add(answer("C2", SuggestionVerdict.FITS, "travailleurs sont protégées sur chaque site (§1)"));

        assertThat(service.analyze(QMS, EVIDENCE).proposed()).isEqualTo(1);

        assertThat(repository.byTarget(S52).getAssessment().passage())
                .isEqualTo("travailleurs sont protégées sur chaque site");
        assertThat(repository.byTarget(S52).getAssessment().passagePage()).isEqualTo(2);
    }

    @Test
    void ecarte_les_reponses_irrecevables() {
        answers.add(answer("C9", SuggestionVerdict.FITS, "Nous nous engageons à améliorer en continu"));
        answers.add(answer("C1", SuggestionVerdict.DOES_NOT_FIT, "Nous nous engageons à améliorer en continu"));
        answers.add(answer("C1", SuggestionVerdict.FITS, "Nous nous engageons à améliorer en continu"));
        answers.add(answer("C2", SuggestionVerdict.FITS, "Une citation qui n'est nulle part dans le document"));
        answers.add(new RawAssessment("C2", null, 90, "j", PAGE2, List.of()));

        SuggestionDto.AnalysisResult r = service.analyze(QMS, EVIDENCE);

        assertThat(r.outcome()).isEqualTo(AnalysisOutcome.NOTHING_TO_PROPOSE);
        assertThat(r.proposed()).isZero();
    }

    @Test
    void un_partiel_sans_manque_est_ecarte_et_le_texte_tronque_est_signale() {
        truncated = true;
        answers.add(answer("C1", SuggestionVerdict.PARTIAL, "Nous nous engageons à améliorer en continu"));
        answers.add(answer("C2", SuggestionVerdict.FITS, "travailleurs sont protégées sur chaque site"));

        SuggestionDto.AnalysisResult r = service.analyze(QMS, EVIDENCE);

        assertThat(r.proposed()).isEqualTo(1);
        assertThat(repository.byTarget(S52).getAssessment().textTruncated()).isTrue();
    }

    @Test
    void un_document_sans_pages_ne_cite_pas_de_numero() {
        content = Optional.of(new DocumentContent(content.get().ref(), List.of(PAGE1 + " " + PAGE2), false));
        answers.add(answer("C1", SuggestionVerdict.FITS, "Nous nous engageons à améliorer en continu"));

        service.analyze(QMS, EVIDENCE);

        assertThat(repository.byTarget(E52).getAssessment().passagePage()).isNull();
    }

    @Test
    void une_preuve_qui_n_est_pas_un_document_ne_produit_rien() {
        evidence.put(EVIDENCE, new SourceEvidence(EVIDENCE, QMS, Q52, Q521, null));
        assertThat(service.analyze(QMS, EVIDENCE).outcome()).isEqualTo(AnalysisOutcome.NOT_A_DOCUMENT);
        assertThat(repository.store).isEmpty();
    }

    @Test
    void une_preuve_inconnue_ou_d_une_autre_adoption_est_introuvable() {
        UUID unknown = UUID.randomUUID();
        assertThatThrownBy(() -> service.analyze(QMS, unknown)).isInstanceOf(SuggestionNotFoundException.class);
        assertThatThrownBy(() -> service.analyze(EMS, EVIDENCE)).isInstanceOf(SuggestionNotFoundException.class);
    }

    @Test
    void sans_lien_au_catalogue_rien_n_est_propose() {
        links.clear();
        assertThat(service.analyze(QMS, EVIDENCE).outcome()).isEqualTo(AnalysisOutcome.NO_CANDIDATE);
        assertThat(requests).isEmpty();
    }

    @Test
    void un_document_illisible_ne_produit_rien() {
        content = Optional.empty();
        assertThat(service.analyze(QMS, EVIDENCE).outcome()).isEqualTo(AnalysisOutcome.DOCUMENT_UNREADABLE);
        assertThat(repository.store).isEmpty();
    }

    @Test
    void l_origine_est_le_code_que_le_lien_nomme_et_une_exigence_ne_compte_qu_une_fois() {
        standards.clauses.put(EMS + "5.2.1", new StandardsCatalog.ClauseText("5.2.1", "Politique", null,
                List.of("Établir")));
        links.clear();
        links.add(new CatalogueLink(Q521, E521, CatalogueLinkType.EQUIVALENT, 100));
        links.add(new CatalogueLink(Q521, S61, CatalogueLinkType.RELATED, 60));
        answers.add(answer("C1", SuggestionVerdict.FITS, "Nous nous engageons à améliorer en continu"));
        answers.add(answer("C2", SuggestionVerdict.FITS, "Nous nous engageons à améliorer en continu"));

        service.analyze(QMS, EVIDENCE);
        assertThat(repository.byTarget(E521).getOrigin().clause()).isEqualTo(Q521);
        assertThat(repository.byTarget(S61).getOrigin().clause()).isEqualTo(Q521);
        assertThat(service.forAdoption(EMS).compliance().pendingPoints()).isEqualTo(10);

        // La clause entière est visée à son tour : son exigence 5.2.1 l'était déjà.
        links.add(new CatalogueLink(Q52, E52, CatalogueLinkType.EQUIVALENT, 95));
        service.analyze(QMS, EVIDENCE);
        assertThat(repository.byTarget(E52).getOrigin().clause()).isEqualTo(Q52);
        assertThat(service.forAdoption(EMS).compliance().pendingPoints()).isEqualTo(20);
        assertThat(service.overview("iso-14001").compliance().pendingPoints()).isEqualTo(20);
    }

    @Test
    void une_clause_cible_absente_ou_sans_exigence_n_est_pas_soumise() {
        standards.clauses.remove(EMS + "5.2");
        standards.clauses.put(OHS + "5.2", new StandardsCatalog.ClauseText("5.2", "Politique", null, List.of()));

        SuggestionDto.AnalysisResult r = service.analyze(QMS, EVIDENCE);

        assertThat(r.outcome()).isEqualTo(AnalysisOutcome.NOTHING_TO_PROPOSE);
        assertThat(r.tooWeak()).isEqualTo(1);
        assertThat(requests).isEmpty();
    }

    @Test
    void seul_un_lien_faible_est_consigne_sans_appeler_l_ia() {
        links.removeIf(l -> l.type() != CatalogueLinkType.RELATED);
        SuggestionDto.AnalysisResult r = service.analyze(QMS, EVIDENCE);
        assertThat(r.outcome()).isEqualTo(AnalysisOutcome.NO_CANDIDATE);
        assertThat(r.tooWeak()).isEqualTo(1);
        assertThat(requests).isEmpty();
    }

    @Test
    void la_clause_d_origine_inconnue_n_empeche_pas_l_analyse() {
        standards.clauses.remove(QMS + "5.2");
        answers.add(answer("C1", SuggestionVerdict.FITS, "Nous nous engageons à améliorer en continu"));
        service.analyze(QMS, EVIDENCE);
        assertThat(requests.get(0).sourceText()).isNull();
    }

    // ------------------------------------------------------------------ lecture

    @Test
    void l_ecran_separe_attente_validees_refusees_et_chiffre_le_gain_possible() {
        answers.add(answer("C1", SuggestionVerdict.PARTIAL, "Nous nous engageons à améliorer en continu",
                "Prévention des pollutions"));
        answers.add(answer("C2", SuggestionVerdict.FITS, "travailleurs sont protégées sur chaque site"));
        service.analyze(QMS, EVIDENCE);

        SuggestionDto.Overview all = service.overview(null);
        assertThat(all.pending()).hasSize(2);
        assertThat(all.tooWeak()).hasSize(1);
        assertThat(all.counters()).isEqualTo(new SuggestionDto.Counters(2, 1, 1));
        assertThat(all.targetStandards()).containsExactly("iso-14001", "iso-45001");
        // 30 exigences, 12 prouvées ; 5.2 de l'ISO 14001 (2 non prouvées) et de l'ISO 45001 (3).
        assertThat(all.compliance()).isEqualTo(new SuggestionDto.Compliance(40, 17));

        SuggestionDto.Overview env = service.overview("iso-14001");
        assertThat(env.pending()).hasSize(1);
        assertThat(env.tooWeak()).isEmpty();
        assertThat(env.compliance()).isEqualTo(new SuggestionDto.Compliance(40, 20));
        assertThat(service.overview(" ").pending()).hasSize(2);

        UUID id = env.pending().get(0).id();
        service.refuse(id, RefusalReason.INSUFFICIENT_CONTENT);
        SuggestionDto.Overview afterRefusal = service.overview("iso-14001");
        assertThat(afterRefusal.refused()).hasSize(1);
        assertThat(afterRefusal.pending()).isEmpty();
        assertThat(afterRefusal.compliance().pendingPoints()).isZero();
    }

    @Test
    void un_perimetre_sans_exigence_n_affiche_pas_de_taux() {
        assertThat(service.overview("iso-27001").compliance()).isEqualTo(new SuggestionDto.Compliance(null, 0));
    }

    @Test
    void l_espace_d_une_norme_montre_les_suggestions_nees_de_ses_preuves() {
        answers.add(answer("C1", SuggestionVerdict.PARTIAL, "Nous nous engageons à améliorer en continu",
                "Prévention des pollutions"));
        answers.add(answer("C2", SuggestionVerdict.FITS, "travailleurs sont protégées sur chaque site"));
        service.analyze(QMS, EVIDENCE);

        SuggestionDto.AdoptionSuggestions qms = service.forAdoption(QMS);
        assertThat(qms.pending()).extracting(SuggestionDto.SuggestionView::targetStandardCode)
                .containsExactlyInAnyOrder("iso-14001", "iso-45001");
        // Aucune suggestion ne vise l'ISO 9001 : rien d'autre que le prouvé.
        assertThat(qms.compliance()).isEqualTo(new SuggestionDto.AdoptionCompliance(QMS, "iso-9001", 40, 0, 0));

        // L'ISO 14001 ne porte aucune preuve d'origine ici, mais une suggestion la vise.
        SuggestionDto.AdoptionSuggestions ems = service.forAdoption(EMS);
        assertThat(ems.pending()).isEmpty();
        assertThat(ems.compliance()).isEqualTo(new SuggestionDto.AdoptionCompliance(EMS, "iso-14001", 40, 20, 1));
    }

    @Test
    void une_suggestion_en_attente_ne_compte_jamais_dans_le_prouve() {
        answers.add(answer("C1", SuggestionVerdict.FITS, "Nous nous engageons à améliorer en continu"));
        answers.add(answer("C2", SuggestionVerdict.FITS, "travailleurs sont protégées sur chaque site"));
        int provenBefore = service.forAdoption(EMS).compliance().provenPercent();
        service.analyze(QMS, EVIDENCE);

        SuggestionDto.AdoptionCompliance ems = service.forAdoption(EMS).compliance();
        assertThat(ems.provenPercent()).isEqualTo(provenBefore);
        assertThat(ems.pendingPoints()).isEqualTo(20);

        service.refuse(repository.byTarget(E52).getId(), RefusalReason.OUT_OF_SCOPE);
        assertThat(service.forAdoption(EMS).compliance())
                .isEqualTo(new SuggestionDto.AdoptionCompliance(EMS, "iso-14001", 40, 0, 0));
    }

    @Test
    void une_adoption_retiree_n_a_plus_de_conformite_a_montrer() {
        assertThat(service.forAdoption(UUID.randomUUID()))
                .isEqualTo(new SuggestionDto.AdoptionSuggestions(List.of(), null));
    }

    @Test
    void la_conformite_se_lit_norme_par_norme_pour_la_matrice() {
        answers.add(answer("C1", SuggestionVerdict.PARTIAL, "Nous nous engageons à améliorer en continu",
                "Prévention des pollutions"));
        answers.add(answer("C2", SuggestionVerdict.FITS, "travailleurs sont protégées sur chaque site"));
        service.analyze(QMS, EVIDENCE);

        List<SuggestionDto.AdoptionCompliance> all = service.complianceByAdoption();
        assertThat(all).hasSize(4);
        assertThat(all.get(0)).isEqualTo(new SuggestionDto.AdoptionCompliance(QMS, "iso-9001", 40, 0, 0));
        assertThat(all.get(1)).isEqualTo(new SuggestionDto.AdoptionCompliance(EMS, "iso-14001", 40, 20, 1));
        assertThat(all.get(2)).isEqualTo(new SuggestionDto.AdoptionCompliance(OHS, "iso-45001", 40, 30, 1));
        // Une norme sans exigence n'affiche pas de taux.
        assertThat(all.get(3).provenPercent()).isNull();
        assertThat(all.get(3).pendingPoints()).isZero();
    }

    // ------------------------------------------------------------------ décisions

    private UUID pendingFor(ClauseKey target, SuggestionVerdict verdict) {
        answers.add(verdict == SuggestionVerdict.PARTIAL
                ? answer("C1", verdict, "Nous nous engageons à améliorer en continu", "Prévention des pollutions")
                : answer("C1", verdict, "Nous nous engageons à améliorer en continu"));
        answers.add(answer("C2", verdict == SuggestionVerdict.PARTIAL ? SuggestionVerdict.FITS : verdict,
                "travailleurs sont protégées sur chaque site"));
        service.analyze(QMS, EVIDENCE);
        return repository.byTarget(target).getId();
    }

    @Test
    void accepter_pose_les_preuves_et_trace_la_decision() {
        UUID id = pendingFor(E52, SuggestionVerdict.FITS);

        SuggestionDto.SuggestionView v = service.accept(id);

        assertThat(v.status()).isEqualTo(SuggestionStatus.ACCEPTED);
        assertThat(v.decidedAt()).isEqualTo(NOW);
        assertThat(attached).singleElement().asString()
                .startsWith(EMS + "|5.2|" + DOCUMENT + "|Rattachement validé depuis une suggestion")
                .contains("« Équivalente »", "verdict « Convient »", "v3.", "|" + ACTOR);
        assertThat(audited).containsExactly("ACCEPTED:2");
    }

    @Test
    void accepter_comme_partielle_dit_ce_qui_manque() {
        UUID id = pendingFor(E52, SuggestionVerdict.PARTIAL);

        service.acceptAsPartial(id);

        assertThat(attached).singleElement().asString()
                .contains("Acceptée comme partielle", "Ce qui manque : Prévention des pollutions.");
        assertThat(audited).containsExactly("ACCEPTED_PARTIAL:2");
    }

    @Test
    void un_convient_accepte_comme_partiel_n_invente_pas_de_manque() {
        UUID id = pendingFor(S52, SuggestionVerdict.FITS);
        service.acceptAsPartial(id);
        assertThat(attached).singleElement().asString().contains("« Couvre »").doesNotContain("Ce qui manque");
    }

    @Test
    void refuser_ne_pose_aucune_preuve() {
        UUID id = pendingFor(E52, SuggestionVerdict.FITS);
        service.refuse(id, RefusalReason.OUT_OF_SCOPE);
        assertThat(attached).isEmpty();
        assertThat(audited).containsExactly("REFUSED:0");
        assertThat(repository.store.get(id).getRefusalReason()).isEqualTo(RefusalReason.OUT_OF_SCOPE);
    }

    @Test
    void un_partiel_ne_s_accepte_pas_en_entier() {
        UUID id = pendingFor(E52, SuggestionVerdict.PARTIAL);
        assertThatThrownBy(() -> service.accept(id)).isInstanceOf(SuggestionStateException.class);
        assertThat(attached).isEmpty();
        assertThat(audited).isEmpty();
    }

    @Test
    void la_preuve_d_origine_retiree_empeche_l_acceptation_pas_le_refus() {
        UUID id = pendingFor(E52, SuggestionVerdict.FITS);
        evidence.clear();
        assertThatThrownBy(() -> service.accept(id)).isInstanceOf(SuggestionStateException.class);
        assertThat(attached).isEmpty();
        UUID other = repository.byTarget(S52).getId();
        assertThat(service.refuse(other, RefusalReason.OTHER).status()).isEqualTo(SuggestionStatus.REFUSED);
    }

    @Test
    void une_suggestion_inconnue_est_introuvable() {
        UUID unknown = UUID.randomUUID();
        assertThatThrownBy(() -> service.accept(unknown)).isInstanceOf(SuggestionNotFoundException.class);
    }

    @Test
    void la_construction_exige_chaque_port() {
        assertThatThrownBy(() -> new EvidenceSuggestionService(null, null, null, null, null, null, null,
                null, null, null, null, null)).isInstanceOf(NullPointerException.class);
    }

    // ------------------------------------------------------------------ doublures

    /** Trois adoptions ; chacune 10 exigences, dont 4 prouvées ; la 5.2 en a 3 dont 1 prouvée. */
    static final class FakeCatalog implements StandardsCatalog {

        static final UUID R521 = UUID.randomUUID();
        static final UUID R522 = UUID.randomUUID();
        static final UUID R523 = UUID.randomUUID();
        static final UUID R61 = UUID.randomUUID();

        final Map<String, ClauseText> clauses = new HashMap<>();
        final Set<String> proven = new java.util.HashSet<>();

        FakeCatalog() {
            for (UUID adoption : List.of(QMS, EMS, OHS)) {
                clauses.put(adoption + "5.2", new ClauseText("5.2", "Politique", "Établir la politique",
                        List.of("Établir", "Communiquer", "Tenir à jour")));
                clauses.put(adoption + "6.1", new ClauseText("6.1", "Risques", null, List.of("Identifier")));
            }
        }

        @Override
        public List<Adoption> activeAdoptions() {
            return List.of(new Adoption(QMS, "iso-9001", "ISO 9001"), new Adoption(EMS, "iso-14001", "ISO 14001"),
                    new Adoption(OHS, "iso-45001", "ISO 45001"), new Adoption(UUID.randomUUID(), "iso-9001", "doublon"));
        }

        @Override
        public Optional<ClauseText> findClause(UUID adoptionId, String clauseCode) {
            return Optional.ofNullable(clauses.get(adoptionId + clauseCode));
        }

        @Override
        public boolean isProvenBy(UUID adoptionId, String code, UUID documentId) {
            return proven.contains(adoptionId + code + documentId);
        }

        @Override
        public Compliance compliance(UUID adoptionId) {
            if (!Set.of(QMS, EMS, OHS).contains(adoptionId)) {
                return new Compliance(0, 0, Map.of());
            }
            return new Compliance(10, 4, Map.of(
                    "5.2", adoptionId.equals(EMS) ? Set.of(R521, R522) : Set.of(R521, R522, R523),
                    "5.2.1", Set.of(R521), "6.1", Set.of(R61)));
        }
    }

    static final class InMemoryUnproposed implements UnproposedAnalysisRepository {

        final Set<String> keys = new HashSet<>();

        static String key(UUID tenantId, UUID evidenceId, ClauseKey target, UUID versionId) {
            return tenantId + "|" + evidenceId + "|" + target + "|" + versionId;
        }

        @Override
        public boolean exists(UUID tenantId, UUID sourceEvidenceId, ClauseKey target, UUID documentVersionId) {
            return keys.contains(key(tenantId, sourceEvidenceId, target, documentVersionId));
        }

        @Override
        public void record(UUID tenantId, UUID sourceEvidenceId, ClauseKey target, UUID documentVersionId,
                           Instant at) {
            keys.add(key(tenantId, sourceEvidenceId, target, documentVersionId));
        }
    }

    static final class InMemoryRepository implements EvidenceSuggestionRepository {

        final Map<UUID, EvidenceSuggestion> store = new LinkedHashMap<>();

        @Override
        public EvidenceSuggestion save(EvidenceSuggestion suggestion) {
            store.put(suggestion.getId(), suggestion);
            return suggestion;
        }

        @Override
        public Optional<EvidenceSuggestion> findById(UUID tenantId, UUID id) {
            return Optional.ofNullable(store.get(id)).filter(s -> s.getTenantId().equals(tenantId));
        }

        @Override
        public List<EvidenceSuggestion> findByTenant(UUID tenantId) {
            return store.values().stream().filter(s -> s.getTenantId().equals(tenantId))
                    .sorted(Comparator.comparing(EvidenceSuggestion::getCreatedAt).reversed()).toList();
        }

        @Override
        public boolean existsFor(UUID tenantId, UUID sourceEvidenceId, ClauseKey target) {
            return store.values().stream().anyMatch(s -> s.getTenantId().equals(tenantId)
                    && s.getOrigin().evidenceId().equals(sourceEvidenceId)
                    && s.getTarget().clause().equals(target));
        }

        EvidenceSuggestion byTarget(ClauseKey target) {
            return store.values().stream().filter(s -> s.getTarget().clause().equals(target)).findFirst().orElseThrow();
        }
    }
}
