package com.openlab.qualitos.quality.procedure.application;

import com.openlab.qualitos.quality.procedure.application.GedGroundingPort.GroundingPassage;
import com.openlab.qualitos.quality.procedure.application.WebSearchPort.WebResult;
import com.openlab.qualitos.quality.procedure.application.WebSearchPort.WebSearchQuery;
import com.openlab.qualitos.quality.procedure.domain.AiDraftReview;
import com.openlab.qualitos.quality.procedure.domain.AiSource;
import com.openlab.qualitos.quality.procedure.domain.ContentFingerprint;
import com.openlab.qualitos.quality.procedure.domain.GenerationAlreadyRunningException;
import com.openlab.qualitos.quality.procedure.domain.GenerationFailure;
import com.openlab.qualitos.quality.procedure.domain.GenerationJob;
import com.openlab.qualitos.quality.procedure.domain.GenerationJobNotFoundException;
import com.openlab.qualitos.quality.procedure.domain.GenerationJobRepository;
import com.openlab.qualitos.quality.procedure.domain.GenerationMode;
import com.openlab.qualitos.quality.procedure.domain.Procedure;
import com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog;
import com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.Option;
import com.openlab.qualitos.quality.procedure.domain.ProcedureCriteria;
import com.openlab.qualitos.quality.procedure.domain.ProcedureLanguage;
import com.openlab.qualitos.quality.procedure.domain.ProcedureListing;
import com.openlab.qualitos.quality.procedure.domain.ProcedureNotFoundException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureRepository;
import com.openlab.qualitos.quality.procedure.domain.ProcedureSection;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStateException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureText;
import com.openlab.qualitos.quality.procedure.domain.ProcedureValidationException;
import com.openlab.qualitos.quality.procedure.domain.SignatoryStatus;
import com.openlab.qualitos.quality.procedure.domain.SourceKind;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Orchestration de la rédaction de procédures assistée (ADR 0166).
 *
 * <p>Classe simple : ni transaction ni droit ici, ils se posent au contrôleur.
 * Les règles (invalidation, signatures, approbation, versions) sont celles de
 * l'agrégat {@link Procedure} ; le service ne fait que les nourrir : le client,
 * l'acteur et l'horloge entrent par leurs ports.
 *
 * <p>La génération par l'IA s'appuie sur trois sources, toutes montrées à
 * l'utilisateur (§22 #13) : les normes adoptées par le client, les passages de sa
 * GED, et une recherche web à sens unique bâtie sur les seuls codes des listes
 * fermées (ADR 0167). Aucune source n'est indispensable : une source muette rend
 * une liste vide et la rédaction se poursuit ; seule l'IA, elle, échoue fermé.
 *
 * <p>La rédaction par l'IA dure le temps d'une réponse de modèle (plus d'une minute
 * sur un modèle local sans GPU) : elle est une tâche de fond. La demande valide les
 * critères, inscrit la tâche et rend la main ; le travail s'exécute sur le fil de
 * {@link GenerationExecutor}, et l'écran lit l'état de la tâche. Le modèle local,
 * immédiat, reste synchrone.
 */
public class ProcedureService {

    static final int GED_PASSAGES = 5;
    static final String EMPTY_SECTION_TEXT = "À compléter.";
    static final String NEW_SECTION = "Nouvelle section";

    private final ProcedureRepository repository;
    private final ProcedureAiPort ai;
    private final ProcedureRenderPort render;
    private final GedGroundingPort ged;
    private final WebSearchPort web;
    private final TenantNormsPort norms;
    private final DirectoryPort directory;
    private final ProcedureSealPort seals;
    private final ProcedureAuditPort audit;
    private final GedPublicationPort gedPublication;
    private final SourceScreeningPort screening;
    private final ProcedureTransactions transactions;
    private final GenerationJobRepository jobs;
    private final GenerationExecutor executor;
    private final GenerationAdmission admission;
    private final GenerationFailures failures;
    private final TenantProvider tenants;
    private final ActorProvider actors;
    private final Clock clock;

    public ProcedureService(ProcedureRepository repository, ProcedureAiPort ai, ProcedureRenderPort render,
                            GedGroundingPort ged, WebSearchPort web, TenantNormsPort norms,
                            DirectoryPort directory, ProcedureSealPort seals, ProcedureAuditPort audit,
                            GedPublicationPort gedPublication, SourceScreeningPort screening,
                            ProcedureTransactions transactions, GenerationJobRepository jobs,
                            GenerationExecutor executor, GenerationAdmission admission,
                            GenerationFailures failures, TenantProvider tenants,
                            ActorProvider actors, Clock clock) {
        this.repository = repository;
        this.ai = ai;
        this.render = render;
        this.ged = ged;
        this.web = web;
        this.norms = norms;
        this.directory = directory;
        this.seals = seals;
        this.audit = audit;
        this.gedPublication = gedPublication;
        this.screening = screening;
        this.transactions = transactions;
        this.jobs = jobs;
        this.executor = executor;
        this.admission = admission;
        this.failures = failures;
        this.tenants = tenants;
        this.actors = actors;
        this.clock = clock;
    }

    // ---------- lecture ----------

    /** Les listes fermées de la fenêtre « Nouvelle procédure ». */
    public ProcedureDto.Options options() {
        List<ProcedureDto.CategoryOption> categories = ProcedureCatalog.CATEGORIES.stream()
                .map(c -> new ProcedureDto.CategoryOption(c.code(), c.label(), c.type().name(), c.prefix(),
                        c.subcategories()))
                .toList();
        List<Option> types = Stream.of(ProcedureCatalog.ProcessType.values())
                .map(t -> new Option(t.name(), t.label())).toList();
        List<ProcedureDto.DetailOption> details = Stream.of(ProcedureCatalog.DetailLevel.values())
                .map(d -> new ProcedureDto.DetailOption(d.name(), d.label(), d.steps())).toList();
        return new ProcedureDto.Options(categories, ProcedureCatalog.PILOT_FUNCTIONS,
                ProcedureCatalog.SIGNATORY_FUNCTIONS, ProcedureCatalog.SECTORS, ProcedureCatalog.REFERENTIALS,
                types, details, ProcedureCatalog.ADDITIONAL_SECTIONS);
    }

    /**
     * Les procédures du client. Sans droit de rédaction, on ne voit que celles qu'on a
     * créées ou qu'on doit signer. Seules les colonnes de résumé sont lues.
     */
    public List<ProcedureDto.Summary> list(boolean seesAll) {
        UUID tenant = tenants.requireTenantId();
        List<ProcedureListing> rows = seesAll ? repository.findListing(tenant)
                : repository.findListingVisibleTo(tenant, actors.currentUserId());
        return rows.stream()
                .map(p -> new ProcedureDto.Summary(p.id(), p.code(), p.titre(), p.version(), p.status(),
                        p.updatedAt()))
                .toList();
    }

    public Procedure get(UUID id, boolean seesAll) {
        return load(id, seesAll);
    }

    // ---------- génération ----------

    /**
     * Les critères validés d'une demande, avec le client et l'acteur lus du jeton AU
     * MOMENT de la demande : le fil de fond n'a pas à les relire.
     */
    record Request(UUID tenant, UUID actor, String actorName, GenerationMode mode, ProcedureCriteria criteria) {
    }

    /**
     * « Générer la procédure ». Les critères et le rédacteur se valident ici, dans la
     * demande : un refus (400, annuaire injoignable) répond tout de suite. Le modèle
     * local rend la procédure ; l'IA rend la tâche de fond qui la rédige.
     */
    public GenerationOutcome generate(ProcedureDto.GenerateCommand c) {
        Request r = prepare(c);
        if (r.mode() == GenerationMode.AI) {
            return new GenerationOutcome.Started(start(r));
        }
        return new GenerationOutcome.Drafted(record(r, LocalProcedureModel.of(r.criteria()), List.of(), ""));
    }

    private Request prepare(ProcedureDto.GenerateCommand c) {
        UUID tenant = tenants.requireTenantId();
        UUID actor = actors.currentUserId();
        if (c.mode() == null) {
            throw new ProcedureValidationException("Mode de génération manquant.");
        }
        DirectoryPort.Person redacteur = c.redacteurAccountId() == null ? null
                : directory.find(c.redacteurAccountId()).orElseThrow(
                        () -> new ProcedureValidationException("Le rédacteur n'est pas dans l'annuaire."));
        // Le modèle local n'existe qu'en français : la procédure qu'il crée est en français,
        // quelle que soit la langue demandée ; la fenêtre le dit avant de le proposer.
        String language = c.mode() == GenerationMode.LOCAL ? ProcedureLanguage.FR.code() : c.language();
        ProcedureCriteria criteria = ProcedureCriteria.fromCodes(c.organisation(), c.redacteurAccountId(),
                redacteur == null ? "" : redacteur.displayName(), redacteur == null ? "" : redacteur.email(),
                c.pilotFunction(), c.category(), c.subcategory(), c.type(), c.detail(), c.sector(),
                c.referentials(), c.context(), language);
        return new Request(tenant, actor, actors.currentUserName(), c.mode(), criteria);
    }

    /**
     * Passe d'abord les garde-fous IA du client (débit, quota, disjoncteur) : un refus
     * ne prend aucune place. Inscrit ensuite la tâche dans une transaction courte,
     * validée AVANT que le fil de fond ne la lise, puis la lui confie. Une génération à
     * la fois par demandeur : une tâche en cours refuse la suivante (409), sauf si son
     * échéance est passée. Un client qui occupe toutes ses places reçoit 429, un fil
     * plein 503.
     */
    private GenerationJob start(Request r) {
        admission.admit(r.tenant());
        List<UUID> expired = new ArrayList<>();
        GenerationJob job = transactions.write(() -> {
            Instant now = clock.instant();
            Optional<GenerationJob> running = jobs.findRunning(r.tenant(), r.actor());
            if (running.isPresent()) {
                GenerationJob previous = running.get();
                if (!previous.expireIfOverdue(now)) {
                    throw new GenerationAlreadyRunningException();
                }
                jobs.save(previous);
                expired.add(previous.id());
            }
            return jobs.save(GenerationJob.start(UUID.randomUUID(), r.tenant(), r.actor(), now));
        });
        expired.forEach(executor::cancel);
        UUID jobId = job.id();
        GenerationExecutor.Admission admitted = executor.submit(r.tenant(), jobId, () -> runAi(r, jobId));
        if (admitted == GenerationExecutor.Admission.TENANT_BUSY) {
            finish(r.tenant(), jobId, TENANT_BUSY);
            throw new ProcedureGenerationTenantBusyException();
        }
        if (admitted != GenerationExecutor.Admission.ACCEPTED) {
            finish(r.tenant(), jobId, SATURATED);
            throw new ProcedureGenerationSaturatedException();
        }
        return job;
    }

    /** L'échec inscrit quand le fil de fond est plein. */
    static final GenerationFailure SATURATED = new GenerationFailure("procedure-generation-saturated", 503,
            ProcedureGenerationSaturatedException.MESSAGE);

    /** L'échec inscrit quand le client occupe déjà toutes ses places. */
    static final GenerationFailure TENANT_BUSY = new GenerationFailure("procedure-generation-tenant-busy", 429,
            ProcedureGenerationTenantBusyException.MESSAGE);

    /**
     * Le travail de fond : les sources et le modèle répondent hors transaction ; seule
     * l'écriture en ouvre une, où la procédure, son journal et la fin de la tâche
     * s'enregistrent ensemble. Une tâche qui n'est plus en cours (interrompue entre-
     * temps) annule l'écriture : aucune procédure n'apparaît après un échec annoncé.
     */
    void runAi(Request r, UUID jobId) {
        try {
            AiDraft d = draftWithAi(r.criteria());
            transactions.write(() -> {
                GenerationJob job = jobs.findById(r.tenant(), jobId)
                        .orElseThrow(() -> new GenerationJobNotFoundException(jobId));
                if (!job.running()) {
                    throw new ProcedureStateException("Cette génération est déjà terminée.");
                }
                Procedure saved = record(r, d.draft(), d.sources(), d.note());
                job.succeed(saved.id(), clock.instant());
                jobs.save(job);
                return saved;
            });
        } catch (RuntimeException e) {
            finish(r.tenant(), jobId, failures.describe(e));
        }
    }

    /** La tâche passe en échec, si elle est encore en cours. */
    private void finish(UUID tenant, UUID jobId, GenerationFailure why) {
        transactions.write(() -> {
            jobs.findById(tenant, jobId).filter(GenerationJob::running).ifPresent(job -> {
                job.fail(why, clock.instant());
                jobs.save(job);
            });
            return null;
        });
    }

    /**
     * L'état d'une génération, pour son seul demandeur chez son client (404 sinon,
     * ADR 0081). Une tâche en cours au-delà de son échéance passe en échec ici.
     */
    public GenerationJob generation(UUID jobId) {
        UUID tenant = tenants.requireTenantId();
        UUID actor = actors.currentUserId();
        GenerationJob job = jobs.findById(tenant, jobId).filter(j -> j.isRequestedBy(actor))
                .orElseThrow(() -> new GenerationJobNotFoundException(jobId));
        if (!job.expireIfOverdue(clock.instant())) {
            return job;
        }
        try {
            GenerationJob expired = transactions.write(() -> jobs.save(job));
            executor.cancel(jobId);
            return expired;
        } catch (ProcedureStateException e) {
            // Le fil de fond vient de la terminer : son état fait foi.
            return jobs.findById(tenant, jobId).orElseThrow(() -> new GenerationJobNotFoundException(jobId));
        }
    }

    /**
     * L'arrêt du moteur : une tâche que cette instance menait est interrompue, son
     * demandeur l'apprend à la lecture suivante au lieu d'attendre l'échéance.
     */
    public void interrupt(UUID tenant, UUID jobId) {
        finish(tenant, jobId, GenerationFailure.INTERRUPTED);
        executor.cancel(jobId);
    }

    /**
     * Le balayage : les tâches en cours dont l'échéance est passée, tous clients
     * confondus, passent en échec ; celles que cette instance menait encore sont
     * abandonnées, leur place rendue.
     */
    public int failOverdueGenerations() {
        int failed = transactions.write(() -> jobs.failOverdue(clock.instant()));
        if (failed > 0) {
            executor.inFlight().forEach((jobId, tenant) -> {
                if (jobs.findById(tenant, jobId).map(j -> !j.running()).orElse(true)) {
                    executor.cancel(jobId);
                }
            });
        }
        return failed;
    }

    /** Le brouillon de l'IA, les sources qui l'ont nourri, et la note du filtrage pour le journal. */
    record AiDraft(ProcedureAiPort.Draft draft, List<AiSource> sources, String note) {
    }

    private AiDraft draftWithAi(ProcedureCriteria criteria) {
        List<AiSource> sources = new ArrayList<>();
        List<String> normCodes = norms.adoptedStandardCodes();
        Screened screened = screen(
                ged.passages(ProcedurePrompts.groundingQuery(criteria), GED_PASSAGES),
                web.search(new WebSearchQuery(
                        criteria.referentials().stream().map(Option::code).toList(), criteria.category().code(),
                        criteria.subcategory().code(), criteria.sector().code(), criteria.type().name())));
        List<GroundingPassage> passages = screened.passages();
        List<WebResult> results = screened.results();
        ProcedureAiPort.Draft draft = ai.draft(ProcedurePrompts.system(criteria.language()),
                ProcedurePrompts.generation(criteria, normCodes, passages, results), criteria.detail().minSteps(),
                criteria.allowedReferences());
        normCodes.forEach(n -> sources.add(new AiSource(SourceKind.NORME, n, n, "")));
        passages.forEach(g -> sources.add(new AiSource(SourceKind.GED, g.documentTitle(), g.documentCode(),
                g.excerpt())));
        results.forEach(w -> sources.add(new AiSource(SourceKind.WEB, w.title(), w.url(), w.snippet())));
        return new AiDraft(draft, sources, screened.note());
    }

    /**
     * L'écriture de la procédure et de son entrée {@code procedure.generated},
     * ensemble : les sources et le modèle ont répondu hors transaction, seule
     * l'écriture en ouvre une (rejointe par la fin de tâche quand l'IA a rédigé).
     */
    private Procedure record(Request r, ProcedureAiPort.Draft written, List<AiSource> sources, String sourcesNote) {
        return transactions.write(() -> {
            ProcedureCriteria criteria = r.criteria();
            String prefix = "PR-" + criteria.category().prefix() + "-";
            String code = prefix + String.format("%03d", repository.nextSequence(r.tenant(), prefix));
            Instant now = clock.instant();
            List<ProcedureSection> sections = ProcedureDraftMapper.sections(written, criteria.language());
            List<String> notes = written.notes();
            if (r.mode() == GenerationMode.AI) {
                // Les contrôles du brouillon de l'IA (ADR 0173), pas ceux du modèle local écrit à la main.
                AiDraftReview.Result reviewed = AiDraftReview.review(criteria, written.titre(), sections, notes);
                sections = reviewed.sections();
                notes = reviewed.notes();
            }
            Procedure p = Procedure.draft(UUID.randomUUID(), r.tenant(), code, written.titre(), r.mode(),
                    criteria, sections, notes, sources, r.actor(),
                    r.actorName(), now, LocalDate.now(clock));
            Procedure saved = repository.save(p);
            audit.record(r.tenant(), r.actor(), "procedure.generated", saved.id(),
                    saved.code() + " — " + saved.titre() + sourcesNote);
            return saved;
        });
    }

    /**
     * Les sources retenues pour l'invite, le nombre de celles écartées, et si le
     * filtrage était indisponible (toutes les sources extérieures écartées alors).
     */
    record Screened(List<GroundingPassage> passages, List<WebResult> results, int dropped, boolean unavailable) {

        /** Ce que le journal en retient : rien si aucune source n'a été écartée. */
        String note() {
            if (dropped == 0) {
                return "";
            }
            return unavailable
                    ? " — filtrage anti-injection indisponible : " + dropped + " source(s) écartée(s)"
                    : " — " + dropped + " source(s) écartée(s) au filtrage anti-injection";
        }
    }

    /**
     * Filtre chaque source seule, sur le bloc exact qui entrerait dans l'invite : une
     * source suspecte est écartée, la génération se poursuit avec les autres. Si le
     * filtrage ne répond pas, aucune source extérieure n'est retenue (échec fermé) :
     * une source qu'on n'a pas pu filtrer n'entre pas dans l'invite.
     */
    Screened screen(List<GroundingPassage> passages, List<WebResult> results) {
        List<String> fragments = new ArrayList<>();
        for (int i = 0; i < passages.size(); i++) {
            fragments.add(ProcedurePrompts.gedSource(i + 1, passages.get(i)));
        }
        for (int i = 0; i < results.size(); i++) {
            fragments.add(ProcedurePrompts.webSource(i + 1, results.get(i)));
        }
        if (fragments.isEmpty()) {
            return new Screened(passages, results, 0, false);
        }
        List<Boolean> flags;
        try {
            flags = screening.suspicious(fragments);
        } catch (RuntimeException e) {
            flags = null;
        }
        if (flags == null || flags.size() != fragments.size()) {
            return new Screened(List.of(), List.of(), fragments.size(), true);
        }
        List<GroundingPassage> keptGed = new ArrayList<>();
        for (int i = 0; i < passages.size(); i++) {
            if (Boolean.FALSE.equals(flags.get(i))) {
                keptGed.add(passages.get(i));
            }
        }
        List<WebResult> keptWeb = new ArrayList<>();
        for (int i = 0; i < results.size(); i++) {
            if (Boolean.FALSE.equals(flags.get(passages.size() + i))) {
                keptWeb.add(results.get(i));
            }
        }
        return new Screened(keptGed, keptWeb, fragments.size() - keptGed.size() - keptWeb.size(), false);
    }

    // ---------- contenu ----------

    public Procedure updateContent(UUID id, ProcedureDto.ContentCommand c) {
        Procedure p = load(id, true);
        p.checkUnchangedSince(c.lockVersion());
        boolean changed = p.replaceContent(c.titre(), c.organisation(), c.code(), c.dateApplication(),
                c.sections(), c.motif(), actors.currentUserName(), clock.instant(), LocalDate.now(clock));
        if (!changed) {
            return p;
        }
        return saveAndAudit(p, "procedure.content.updated");
    }

    /** « Modifier avec l'IA » : la section réécrite garde sa place, son identifiant et sa nature. */
    public Procedure aiEditSection(UUID id, String sectionId, String instruction) {
        Procedure p = load(id, true);
        String what = ProcedureText.clean(instruction, ProcedureText.MESSAGE, "instruction");
        if (what.isEmpty()) {
            throw new ProcedureValidationException("Décrivez ce qu'il faut changer.");
        }
        ProcedureSection current = p.section(sectionId)
                .orElseThrow(() -> new ProcedureValidationException("Section introuvable : " + sectionId));
        if (!current.type().aiEditable()) {
            // Refusé avant l'appel : l'IA n'a pas à rédiger ce que le document calcule.
            throw new ProcedureStateException("Cette section ne se réécrit pas avec l'IA.");
        }
        ProcedureAiPort.Section answer = ai.section(ProcedurePrompts.system(p.criteria().language()),
                ProcedurePrompts.sectionEdit(p.titre(), p.criteria(), current, what), current.type());
        ProcedureSection rewritten = ProcedureDraftMapper.section(current.id(), answer, current.type());
        p.replaceSection(sectionId, rewritten, what, actors.currentUserName(), clock.instant(),
                LocalDate.now(clock));
        return saveAndAudit(p, "procedure.section.ai-edited");
    }

    /**
     * « + Ajouter une section » : rédigée par l'IA, ou vide (« À compléter. ») quand
     * l'IA n'est pas demandée — comme la maquette en modèle local.
     */
    public Procedure addSection(UUID id, ProcedureDto.AddSectionCommand c) {
        Procedure p = load(id, true);
        String name;
        String description = null;
        if (c.optionCode() != null) {
            name = ProcedureCatalog.additionalSection(c.optionCode())
                    .orElseThrow(() -> new ProcedureValidationException("Section proposée inconnue."))
                    .label();
        } else {
            name = ProcedureText.clean(c.name(), ProcedureText.TITLE, "nom de section");
            description = ProcedureText.clean(c.description(), ProcedureText.MESSAGE, "description de section");
            if (name.isEmpty()) {
                name = description.isEmpty() ? NEW_SECTION : description.length() > 80
                        ? description.substring(0, 80) : description;
            }
        }
        String sectionId = "s" + HexFormat.of().toHexDigits(UUID.randomUUID().getMostSignificantBits());
        ProcedureSection section;
        if (c.useAi()) {
            ProcedureAiPort.Section answer = ai.section(ProcedurePrompts.system(p.criteria().language()),
                    ProcedurePrompts.sectionAdd(p.titre(), p.criteria(), name, description), null);
            section = ProcedureDraftMapper.section(sectionId, answer, null);
        } else {
            section = ProcedureSection.text(sectionId, name, List.of(EMPTY_SECTION_TEXT));
        }
        p.addSection(section, actors.currentUserName(), clock.instant(), LocalDate.now(clock));
        return saveAndAudit(p, "procedure.section.added");
    }

    // ---------- relecture ----------

    public Procedure validate(UUID id) {
        Procedure p = load(id, true);
        p.validate(actors.currentUserName(), clock.instant());
        Procedure saved = repository.save(p);
        audit.record(saved.tenantId(), actors.currentUserId(), "procedure.validated", saved.id(),
                saved.code() + " v" + saved.version());
        return saved;
    }

    public Procedure requestModification(UUID id, String message, boolean seesAll) {
        Procedure p = load(id, seesAll);
        p.requestModification(message, actors.currentUserName(), clock.instant(), LocalDate.now(clock));
        Procedure saved = repository.save(p);
        audit.record(saved.tenantId(), actors.currentUserId(), "procedure.modification.requested", saved.id(),
                saved.code() + " v" + saved.version());
        return saved;
    }

    // ---------- signatures ----------

    /** Les lignes de signataires ; chaque personne se choisit dans l'annuaire, son nom y est lu. */
    public Procedure replaceSignatories(UUID id, List<ProcedureDto.SignatoryCommand> lines) {
        Procedure p = load(id, true);
        if (lines == null || lines.isEmpty()) {
            throw new ProcedureValidationException("Le pilote est un signataire obligatoire.");
        }
        List<Procedure.SignatoryDraft> drafts = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            ProcedureDto.SignatoryCommand l = Objects.requireNonNull(lines.get(i), "signataire");
            DirectoryPort.Person person = l.accountId() == null ? null
                    : directory.find(l.accountId()).orElseThrow(
                            () -> new ProcedureValidationException("Un signataire n'est pas dans l'annuaire."));
            Option function = i == 0 ? p.pilot().function()
                    : ProcedureCatalog.signatoryFunction(l.functionCode()).orElse(null);
            drafts.add(new Procedure.SignatoryDraft(l.id(), l.accountId(),
                    person == null ? "" : person.displayName(), person == null ? "" : person.email(),
                    function, l.required()));
        }
        p.replaceSignatories(drafts, clock.instant());
        return saveAndAudit(p, "procedure.signatories.updated");
    }

    public Procedure requestSignatures(UUID id) {
        Procedure p = load(id, true);
        p.requestSignatures(actors.currentUserName(), clock.instant());
        Procedure saved = repository.save(p);
        audit.record(saved.tenantId(), actors.currentUserId(), "procedure.signatures.requested", saved.id(),
                saved.code() + " v" + saved.version());
        return saved;
    }

    /**
     * « Apposer ma signature ». La dernière signature attendue approuve la procédure :
     * l'empreinte approuvée est alors signée en hybride puis ancrée (§18.2 #5). Si le
     * scellement échoue, l'approbation échoue avec lui — la transaction est annulée.
     *
     * <p>L'approbation s'enregistre AVANT le scellement : une copie périmée (409) est
     * refusée avant qu'aucune empreinte ne parte sur la chaîne, et l'on n'ancre que ce
     * que la base a accepté. Le sceau s'inscrit ensuite dans la même transaction.
     */
    public Procedure sign(UUID id, UUID signatoryId, ProcedureDto.SignCommand c) {
        UUID actor = actors.currentUserId();
        Procedure p = load(id, false);
        Instant now = clock.instant();
        boolean approved = p.sign(signatoryId, actor, c.typedName(), c.certified(), c.contentHash(), now,
                LocalDate.now(clock));
        audit.record(p.tenantId(), actor, "procedure.signed", p.id(), p.code() + " v" + p.version());
        Procedure saved = repository.save(p);
        if (approved) {
            ProcedureSealPort.Seal seal = seals.seal(saved.tenantId(), saved.id(), saved.version(),
                    saved.contentHash());
            saved.recordSeal(seal.signature(), seal.anchorTxRef());
            saved = repository.save(saved);
            audit.record(saved.tenantId(), actor, "procedure.approved", saved.id(),
                    saved.code() + " v" + saved.version() + " — empreinte " + saved.contentHash());
        }
        return saved;
    }

    // ---------- exports et GED ----------

    /**
     * Word ou PDF, dès le brouillon. L'export est inscrit au journal d'audit chaîné du
     * client, pas dans la procédure : relire n'est pas modifier, et une ligne par export
     * dans l'agrégat le ferait grossir sans fin et changerait sa version.
     */
    public ProcedureDto.ExportFile export(UUID id, String format, boolean seesAll) {
        Procedure p = load(id, seesAll);
        RenderableProcedure doc = ProcedureRenderMapper.renderable(p, clock.getZone());
        ProcedureDto.ExportFile file;
        if ("pdf".equals(format)) {
            file = new ProcedureDto.ExportFile(render.renderPdf(doc), ProcedureRenderMapper.filename(p, "pdf"),
                    "application/pdf");
        } else if ("docx".equals(format)) {
            file = new ProcedureDto.ExportFile(render.renderDocx(doc), ProcedureRenderMapper.filename(p, "docx"),
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        } else {
            throw new ProcedureValidationException("Format d'export inconnu : pdf ou docx.");
        }
        audit.record(p.tenantId(), actors.currentUserId(), "procedure.exported", p.id(),
                p.code() + " v" + p.version() + " — " + format.toUpperCase(Locale.ROOT));
        return file;
    }

    /**
     * « Valider et créer le processus » : la version approuvée entre dans la GED comme
     * document de type procédure, rangé sous le processus documentaire choisi, avec son
     * PDF. Une seule fois par version.
     */
    public Procedure publish(UUID id, UUID processId) {
        if (processId == null) {
            throw new ProcedureValidationException("Choisissez le processus documentaire.");
        }
        Procedure p = load(id, true);
        p.checkPublishable();
        byte[] pdf = render.renderPdf(ProcedureRenderMapper.renderable(p, clock.getZone()));
        GedPublicationPort.Published published = gedPublication.publish(new GedPublicationPort.PublishRequest(
                p.gedDocumentId(), p.code(), p.titre(), "Procédure " + p.code() + " — " + p.titre(),
                p.pilot().accountId(), processId, ProcedureRenderMapper.text(p),
                "Version " + p.version() + " approuvée (empreinte " + p.contentHash() + ")", pdf,
                ProcedureRenderMapper.filename(p, "pdf"), sealProof(p)));
        p.markPublished(published.documentId(), published.code(), actors.currentUserName(), clock.instant());
        Procedure saved = repository.save(p);
        audit.record(saved.tenantId(), actors.currentUserId(), "procedure.published", saved.id(),
                saved.code() + " v" + saved.version() + " — " + published.code());
        return saved;
    }

    /**
     * La preuve de l'approbation présentée à la GED : la forme canonique du contenu
     * approuvé (la GED y recalcule l'empreinte), le sceau, l'ancrage et les
     * signatures recueillies.
     */
    private static GedPublicationPort.SealProof sealProof(Procedure p) {
        return new GedPublicationPort.SealProof(p.id(), p.version(), p.sealedHash(),
                ContentFingerprint.canonical(p.titre(), p.sections()), p.sealSignature(), p.anchorTxRef(),
                p.signatories().stream()
                        .filter(s -> s.status() == SignatoryStatus.SIGNED)
                        .map(s -> new GedPublicationPort.SignedBy(s.accountId(), s.displayName(),
                                s.function().label(), s.signedAt(), s.hash()))
                        .toList());
    }

    // ---------- outils ----------

    /** Enregistre puis consigne au journal chaîné : le code et la version, jamais le contenu ni un nom. */
    /**
     * Enregistre et journalise ensemble, dans une transaction d'écriture : ouverte ici
     * quand le geste a appelé l'IA hors transaction, rejointe sinon. Le verrou
     * optimiste refuse l'écriture si la procédure a changé pendant l'appel.
     */
    private Procedure saveAndAudit(Procedure p, String action) {
        return transactions.write(() -> {
            Procedure saved = repository.save(p);
            audit.record(saved.tenantId(), actors.currentUserId(), action, saved.id(),
                    saved.code() + " v" + saved.version());
            return saved;
        });
    }

    private Procedure load(UUID id, boolean seesAll) {
        UUID tenant = tenants.requireTenantId();
        Procedure p = repository.findById(tenant, id).orElseThrow(() -> new ProcedureNotFoundException(id));
        if (!visible(p, seesAll, actors.currentUserId())) {
            // Hors de portée répond 404, jamais 403 (ADR 0081).
            throw new ProcedureNotFoundException(id);
        }
        return p;
    }

    private static boolean visible(Procedure p, boolean seesAll, UUID actor) {
        return seesAll || actor.equals(p.createdBy())
                || p.signatories().stream().anyMatch(s -> actor.equals(s.accountId()));
    }
}
