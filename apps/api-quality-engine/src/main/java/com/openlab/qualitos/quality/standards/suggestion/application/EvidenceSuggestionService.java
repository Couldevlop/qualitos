package com.openlab.qualitos.quality.standards.suggestion.application;

import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisOutcome;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionDto.AnalysisResult;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionDto.SuggestionView;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.DocumentContentReader.DocumentContent;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.EvidenceAssessor.CandidateClause;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.EvidenceAssessor.Outcome;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.EvidenceAssessor.RawAssessment;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.SourceEvidenceLookup.SourceEvidence;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.StandardsCatalog.Adoption;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts.StandardsCatalog.ClauseText;
import com.openlab.qualitos.quality.standards.suggestion.domain.Assessment;
import com.openlab.qualitos.quality.standards.suggestion.domain.Candidate;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import com.openlab.qualitos.quality.standards.suggestion.domain.CandidateSelection;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLinkType;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestion;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestionRepository;
import com.openlab.qualitos.quality.standards.suggestion.domain.PassageLocator;
import com.openlab.qualitos.quality.standards.suggestion.domain.RefusalReason;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionOrigin;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStateException;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStatus;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionTarget;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionVerdict;
import com.openlab.qualitos.quality.standards.suggestion.domain.UnproposedAnalysisRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Propose de rattacher une preuve déposée sur une clause aux clauses équivalentes
 * des autres normes adoptées, puis enregistre la décision humaine.
 *
 * <p>Trois garde-fous tiennent la promesse « l'IA propose, vous décidez » :
 * <ol>
 *   <li>les candidats viennent du catalogue de correspondances, jamais de l'IA ;</li>
 *   <li>une suggestion dont le passage cité est introuvable dans le document est
 *       écartée, et la page affichée est celle où le passage se trouve ;</li>
 *   <li>rien n'entre dans le calcul de conformité avant une acceptation : seule
 *       celle-ci pose les preuves ordinaires du Standards Hub.</li>
 * </ol>
 *
 * <p>Classe simple, sans annotation de cadre : les transactions se posent au
 * contrôleur (CLAUDE.md §18.3).
 */
public class EvidenceSuggestionService {

    private final EvidenceSuggestionRepository repository;
    private final UnproposedAnalysisRepository unproposed;
    private final SuggestionPorts.SourceEvidenceLookup sources;
    private final SuggestionPorts.StandardsCatalog standards;
    private final SuggestionPorts.CatalogueLinks catalogue;
    private final SuggestionPorts.DocumentContentReader documents;
    private final SuggestionPorts.EvidenceAssessor assessor;
    private final SuggestionPorts.EvidenceAttacher attacher;
    private final SuggestionPorts.AuditTrail audit;
    private final SuggestionPorts.TenantProvider tenants;
    private final SuggestionPorts.ActorProvider actors;
    private final Clock clock;

    @SuppressWarnings("java:S107") // un port par dépendance : c'est ce qui rend le cas d'usage testable
    public EvidenceSuggestionService(EvidenceSuggestionRepository repository,
                                     UnproposedAnalysisRepository unproposed,
                                     SuggestionPorts.SourceEvidenceLookup sources,
                                     SuggestionPorts.StandardsCatalog standards,
                                     SuggestionPorts.CatalogueLinks catalogue,
                                     SuggestionPorts.DocumentContentReader documents,
                                     SuggestionPorts.EvidenceAssessor assessor,
                                     SuggestionPorts.EvidenceAttacher attacher,
                                     SuggestionPorts.AuditTrail audit,
                                     SuggestionPorts.TenantProvider tenants,
                                     SuggestionPorts.ActorProvider actors,
                                     Clock clock) {
        this.repository = Objects.requireNonNull(repository);
        this.unproposed = Objects.requireNonNull(unproposed);
        this.sources = Objects.requireNonNull(sources);
        this.standards = Objects.requireNonNull(standards);
        this.catalogue = Objects.requireNonNull(catalogue);
        this.documents = Objects.requireNonNull(documents);
        this.assessor = Objects.requireNonNull(assessor);
        this.attacher = Objects.requireNonNull(attacher);
        this.audit = Objects.requireNonNull(audit);
        this.tenants = Objects.requireNonNull(tenants);
        this.actors = Objects.requireNonNull(actors);
        this.clock = Objects.requireNonNull(clock);
    }

    // ------------------------------------------------------------------ analyse

    /**
     * Analyse une preuve tout juste rattachée. Rejouable : une clause cible déjà
     * proposée pour cette preuve n'est pas soumise une seconde fois, ni une clause
     * cible que l'IA a déjà lue sans rien proposer dans cette version du document.
     */
    public AnalysisResult analyze(UUID adoptionId, UUID evidenceId) {
        UUID tenantId = tenants.requireTenantId();
        SourceEvidence source = sources.find(adoptionId, evidenceId)
                .orElseThrow(() -> new SuggestionNotFoundException("Preuve", evidenceId));
        if (source.documentId() == null) {
            return new AnalysisResult(AnalysisOutcome.NOT_A_DOCUMENT, 0, 0);
        }

        Map<String, Adoption> adoptionByCode = new LinkedHashMap<>();
        for (Adoption a : standards.activeAdoptions()) {
            adoptionByCode.putIfAbsent(a.standardCode(), a);
        }
        CandidateSelection.Result selection = CandidateSelection.select(source.clause(), source.requirement(),
                catalogue.linksAmong(adoptionByCode.keySet()), adoptionByCode.keySet());
        // Une clause que la personne vient de prouver avec cette pièce (ADR 0183) n'est plus à proposer.
        List<Candidate> proposable = fresh(tenantId, evidenceId, selection.proposable()).stream()
                .filter(c -> !standards.isProvenBy(adoptionByCode.get(c.target().standardCode()).adoptionId(),
                        c.target().clauseCode(), source.documentId()))
                .toList();
        List<Candidate> tooWeak = fresh(tenantId, evidenceId, selection.tooWeak());
        if (proposable.isEmpty() && tooWeak.isEmpty()) {
            return new AnalysisResult(AnalysisOutcome.NO_CANDIDATE, 0, 0);
        }

        Optional<DocumentContent> read = documents.read(source.documentId());
        if (read.isEmpty()) {
            return new AnalysisResult(AnalysisOutcome.DOCUMENT_UNREADABLE, 0, 0);
        }
        DocumentContent content = read.get();
        UUID versionId = content.ref().versionId();
        Instant now = clock.instant();

        for (Candidate weak : tooWeak) {
            Adoption target = adoptionByCode.get(weak.target().standardCode());
            repository.save(EvidenceSuggestion.tooWeak(UUID.randomUUID(), tenantId,
                    new SuggestionOrigin(evidenceId, adoptionId, weak.source(), content.ref()),
                    new SuggestionTarget(target.adoptionId(), weak.target(), weak.type(), weak.confidence()), now));
        }

        List<CandidateClause> candidates = new ArrayList<>();
        for (Candidate c : proposable) {
            if (unproposed.exists(tenantId, evidenceId, c.target(), versionId)) {
                continue;
            }
            Adoption target = adoptionByCode.get(c.target().standardCode());
            standards.findClause(target.adoptionId(), c.target().clauseCode())
                    .filter(text -> !text.requirements().isEmpty())
                    .ifPresent(text -> candidates.add(new CandidateClause(
                            "C" + (candidates.size() + 1), c.target(), c.type(), text)));
        }
        if (candidates.isEmpty()) {
            return new AnalysisResult(proposable.isEmpty() ? AnalysisOutcome.NO_CANDIDATE
                    : AnalysisOutcome.NOTHING_TO_PROPOSE, 0, tooWeak.size());
        }

        ClauseText sourceText = standards.findClause(adoptionId, source.clause().clauseCode()).orElse(null);
        Outcome outcome = assessor.assess(new SuggestionPorts.EvidenceAssessor.Request(
                content.ref().title(), content.pages(), source.clause(), sourceText, candidates));

        int proposed = 0;
        Map<String, CandidateClause> byKey = candidates.stream()
                .collect(Collectors.toMap(CandidateClause::key, Function.identity()));
        Map<ClauseKey, Candidate> byTarget = proposable.stream()
                .collect(Collectors.toMap(Candidate::target, Function.identity()));
        Set<String> answered = new HashSet<>();
        Set<String> saved = new HashSet<>();
        Set<String> misquoted = new HashSet<>();
        for (RawAssessment raw : outcome.assessments()) {
            CandidateClause candidate = byKey.get(raw.candidateKey());
            // L'IA ne répond que sur les candidats donnés, et une seule fois chacun.
            if (candidate == null || !answered.add(raw.candidateKey())) {
                continue;
            }
            Optional<Assessment> assessment = toAssessment(raw, outcome, content.paginated());
            if (assessment.isEmpty()) {
                if (isMisquoted(raw, outcome)) {
                    misquoted.add(raw.candidateKey());
                }
                continue;
            }
            Adoption target = adoptionByCode.get(candidate.clause().standardCode());
            Candidate link = byTarget.get(candidate.clause());
            repository.save(EvidenceSuggestion.propose(UUID.randomUUID(), tenantId,
                    new SuggestionOrigin(evidenceId, adoptionId, link.source(), content.ref()),
                    new SuggestionTarget(target.adoptionId(), candidate.clause(), candidate.linkType(),
                            link.confidence()),
                    assessment.get(), now));
            saved.add(raw.candidateKey());
            proposed++;
        }
        // L'IA a lu cette version pour ces clauses : ce qui n'a rien donné ne lui est
        // plus resoumis. Une panne de la passerelle remonte avant d'arriver ici, et un
        // refus qui ne tient pas au document (accès, débit) laisse la version à analyser.
        // Une citation introuvable dit que l'IA a mal cité, pas que le document ne
        // convient pas : la clause reste à analyser.
        for (CandidateClause c : candidates) {
            if (outcome.conclusive() && !saved.contains(c.key()) && !misquoted.contains(c.key())) {
                unproposed.record(tenantId, evidenceId, c.clause(), versionId, now);
            }
        }
        return new AnalysisResult(proposed > 0 ? AnalysisOutcome.PROPOSED : AnalysisOutcome.NOTHING_TO_PROPOSE,
                proposed, tooWeak.size());
    }

    private List<Candidate> fresh(UUID tenantId, UUID evidenceId, List<Candidate> candidates) {
        return candidates.stream()
                .filter(c -> !repository.existsFor(tenantId, evidenceId, c.target()))
                .toList();
    }

    /**
     * Une réponse de l'IA devient une évaluation si elle conclut « convient » ou
     * « partiel », et si le passage qu'elle cite se trouve dans ce qu'elle a lu.
     * Une réponse incomplète (pas de justification, partiel sans manque) est écartée.
     */
    static Optional<Assessment> toAssessment(RawAssessment raw, Outcome outcome, boolean paginated) {
        if (raw.verdict() == null || raw.verdict() == SuggestionVerdict.DOES_NOT_FIT) {
            return Optional.empty();
        }
        Optional<PassageLocator.Located> passage = PassageLocator.locate(outcome.excerpt().pages(), raw.passage());
        if (passage.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new Assessment(raw.verdict(), raw.confidence(), raw.justification(),
                    passage.get().quote(), paginated ? passage.get().page() + 1 : null, raw.missing(),
                    outcome.excerpt().truncated()));
        } catch (IllegalArgumentException incomplete) {
            return Optional.empty();
        }
    }

    /** L'IA conclut que le document répond à la clause, mais sa citation ne s'y trouve pas. */
    private static boolean isMisquoted(RawAssessment raw, Outcome outcome) {
        return raw.verdict() != null && raw.verdict() != SuggestionVerdict.DOES_NOT_FIT
                && PassageLocator.locate(outcome.excerpt().pages(), raw.passage()).isEmpty();
    }

    // ------------------------------------------------------------------ lecture

    /** L'écran « Suggestions de preuves », filtré ou non sur une norme cible. */
    public SuggestionDto.Overview overview(String targetStandardCode) {
        UUID tenantId = tenants.requireTenantId();
        String filter = targetStandardCode == null || targetStandardCode.isBlank() ? null : targetStandardCode;
        List<EvidenceSuggestion> all = repository.findByTenant(tenantId);
        Set<String> targetStandards = new TreeSet<>();
        all.forEach(s -> targetStandards.add(s.getTarget().clause().standardCode()));
        List<EvidenceSuggestion> scoped = all.stream()
                .filter(s -> filter == null || filter.equals(s.getTarget().clause().standardCode()))
                .toList();

        List<SuggestionView> pending = views(scoped, SuggestionStatus.PENDING);
        List<SuggestionView> validated = views(scoped, SuggestionStatus.ACCEPTED, SuggestionStatus.ACCEPTED_PARTIAL);
        List<SuggestionView> refused = views(scoped, SuggestionStatus.REFUSED);
        List<SuggestionView> tooWeak = views(scoped, SuggestionStatus.NOT_PROPOSED);
        int fits = (int) pending.stream().filter(v -> v.verdict() == SuggestionVerdict.FITS).count();
        int partial = (int) pending.stream().filter(v -> v.verdict() == SuggestionVerdict.PARTIAL).count();

        return new SuggestionDto.Overview(pending, validated, refused, tooWeak,
                new SuggestionDto.Counters(pending.size(), fits, partial),
                compliance(filter, scoped), List.copyOf(targetStandards));
    }

    /**
     * L'espace d'une norme : les suggestions en attente nées des preuves posées sur
     * cette adoption — celles qu'on décide là où l'on vient de déposer la preuve —, et
     * la conformité de la norme, prouvée et suggérée en attente.
     */
    public SuggestionDto.AdoptionSuggestions forAdoption(UUID adoptionId) {
        UUID tenantId = tenants.requireTenantId();
        List<EvidenceSuggestion> all = repository.findByTenant(tenantId);
        List<SuggestionView> pending = all.stream()
                .filter(EvidenceSuggestion::isPending)
                .filter(s -> s.getOrigin().adoptionId().equals(adoptionId))
                .map(SuggestionView::of)
                .toList();
        SuggestionDto.AdoptionCompliance compliance = standards.activeAdoptions().stream()
                .filter(a -> a.adoptionId().equals(adoptionId))
                .findFirst()
                .map(a -> complianceOf(a, all))
                .orElse(null);
        return new SuggestionDto.AdoptionSuggestions(pending, compliance);
    }

    /** « Prouvé » et « suggéré en attente », norme adoptée par norme adoptée (matrice SMI). */
    public List<SuggestionDto.AdoptionCompliance> complianceByAdoption() {
        UUID tenantId = tenants.requireTenantId();
        List<EvidenceSuggestion> all = repository.findByTenant(tenantId);
        return standards.activeAdoptions().stream().map(a -> complianceOf(a, all)).toList();
    }

    /**
     * La conformité d'une norme au sens du calcul existant — une exigence est prouvée dès
     * qu'une preuve lui est rattachée —, et ce que les suggestions en attente qui la
     * visent lui ajouteraient. Une exigence encore non prouvée n'est comptée qu'une fois,
     * quel que soit le nombre de suggestions qui la visent, par sa clause ou par son code.
     */
    private SuggestionDto.AdoptionCompliance complianceOf(Adoption adoption, List<EvidenceSuggestion> all) {
        SuggestionPorts.StandardsCatalog.Compliance c = standards.compliance(adoption.adoptionId());
        List<EvidenceSuggestion> pendingHere = all.stream()
                .filter(EvidenceSuggestion::isPending)
                .filter(s -> s.getTarget().adoptionId().equals(adoption.adoptionId()))
                .toList();
        int gain = uncoveredTargets(pendingHere, c);
        if (c.totalRequirements() == 0) {
            return new SuggestionDto.AdoptionCompliance(adoption.adoptionId(), adoption.standardCode(), null, 0,
                    pendingHere.size());
        }
        return new SuggestionDto.AdoptionCompliance(adoption.adoptionId(), adoption.standardCode(),
                (int) Math.round(c.coveredRequirements() * 100d / c.totalRequirements()),
                (int) Math.round(gain * 100d / c.totalRequirements()), pendingHere.size());
    }

    /** Les exigences encore non prouvées que ces suggestions visent, chacune comptée une fois. */
    private static int uncoveredTargets(List<EvidenceSuggestion> pending,
                                        SuggestionPorts.StandardsCatalog.Compliance c) {
        return (int) pending.stream()
                .flatMap(s -> c.uncoveredByCode().getOrDefault(s.getTarget().clause().clauseCode(), Set.of()).stream())
                .distinct()
                .count();
    }

    private static List<SuggestionView> views(List<EvidenceSuggestion> all, SuggestionStatus... statuses) {
        Set<SuggestionStatus> wanted = Set.of(statuses);
        return all.stream().filter(s -> wanted.contains(s.getStatus())).map(SuggestionView::of).toList();
    }

    /**
     * Prouvé : la part des exigences du périmètre qui portent au moins une preuve,
     * comme le calcul d'alignement du Standards Hub. Suggéré en attente : ce que
     * gagneraient ces mêmes exigences si chaque suggestion en attente était
     * acceptée — chaque exigence encore non prouvée d'une clause visée n'est
     * comptée qu'une fois, quel que soit le nombre de suggestions qui la visent.
     * Le périmètre est l'adoption de la norme filtrée, ou toutes les adoptions actives.
     */
    private SuggestionDto.Compliance compliance(String filter, List<EvidenceSuggestion> scoped) {
        int total = 0;
        int covered = 0;
        int gain = 0;
        for (Adoption adoption : standards.activeAdoptions()) {
            if (filter != null && !filter.equals(adoption.standardCode())) {
                continue;
            }
            SuggestionPorts.StandardsCatalog.Compliance c = standards.compliance(adoption.adoptionId());
            total += c.totalRequirements();
            covered += c.coveredRequirements();
            gain += uncoveredTargets(scoped.stream()
                    .filter(EvidenceSuggestion::isPending)
                    .filter(s -> s.getTarget().adoptionId().equals(adoption.adoptionId()))
                    .toList(), c);
        }
        if (total == 0) {
            return new SuggestionDto.Compliance(null, 0);
        }
        return new SuggestionDto.Compliance((int) Math.round(covered * 100d / total),
                (int) Math.round(gain * 100d / total));
    }

    // ------------------------------------------------------------------ décisions

    public SuggestionView accept(UUID id) {
        return decide(id, SuggestionStatus.ACCEPTED, null);
    }

    public SuggestionView acceptAsPartial(UUID id) {
        return decide(id, SuggestionStatus.ACCEPTED_PARTIAL, null);
    }

    public SuggestionView refuse(UUID id, RefusalReason reason) {
        return decide(id, SuggestionStatus.REFUSED, reason);
    }

    private SuggestionView decide(UUID id, SuggestionStatus decision, RefusalReason reason) {
        UUID tenantId = tenants.requireTenantId();
        UUID actor = actors.requireActorId();
        Instant now = clock.instant();
        EvidenceSuggestion s = repository.findById(tenantId, id)
                .orElseThrow(() -> new SuggestionNotFoundException("Suggestion", id));

        int created = 0;
        switch (decision) {
            case ACCEPTED -> s.accept(actor, now);
            case ACCEPTED_PARTIAL -> s.acceptAsPartial(actor, now);
            default -> s.refuse(actor, now, reason);
        }
        if (decision != SuggestionStatus.REFUSED) {
            if (sources.find(s.getOrigin().adoptionId(), s.getOrigin().evidenceId()).isEmpty()) {
                throw new SuggestionStateException(
                        "La preuve d'origine a été retirée : cette suggestion ne peut plus être acceptée");
            }
            created = attacher.attach(s.getTarget().adoptionId(), s.getTarget().clause().clauseCode(),
                    s.getOrigin().document().documentId(), noteFor(s), actor);
        }
        EvidenceSuggestion saved = repository.save(s);
        audit.recordDecision(saved, created);
        return SuggestionView.of(saved);
    }

    /** La note portée par chaque preuve créée : d'où elle vient, et ce qui manque si elle est partielle. */
    static String noteFor(EvidenceSuggestion s) {
        var origin = s.getOrigin();
        String from = "preuve posée sur " + origin.clause().standardCode() + " §" + origin.clause().clauseCode()
                + ", lien du catalogue « " + linkLabel(s.getTarget().linkType()) + " »";
        String document = "Document « " + origin.document().title() + " » v" + origin.document().versionNumber() + ".";
        if (s.getStatus() == SuggestionStatus.ACCEPTED) {
            return "Rattachement validé depuis une suggestion : " + from + ", verdict « Convient ». " + document;
        }
        List<String> missing = s.getAssessment().missing();
        String gaps = missing.isEmpty() ? "" : " Ce qui manque : " + String.join(" ; ", missing) + ".";
        return "Acceptée comme partielle : " + from + "." + gaps + " " + document;
    }

    private static String linkLabel(CatalogueLinkType type) {
        return switch (type) {
            case EQUIVALENT -> "Équivalente";
            case COVERS -> "Couvre";
            case RELATED -> "Liée";
        };
    }
}
