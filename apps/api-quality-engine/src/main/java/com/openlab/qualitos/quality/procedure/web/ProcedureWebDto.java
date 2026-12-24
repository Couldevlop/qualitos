package com.openlab.qualitos.quality.procedure.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.openlab.qualitos.quality.procedure.application.ProcedureDto;
import com.openlab.qualitos.quality.procedure.domain.AiSource;
import com.openlab.qualitos.quality.procedure.domain.GenerationFailure;
import com.openlab.qualitos.quality.procedure.domain.GenerationJob;
import com.openlab.qualitos.quality.procedure.domain.GenerationMode;
import com.openlab.qualitos.quality.procedure.domain.GenerationStatus;
import com.openlab.qualitos.quality.procedure.domain.JournalEntry;
import com.openlab.qualitos.quality.procedure.domain.Procedure;
import com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.Option;
import com.openlab.qualitos.quality.procedure.domain.ProcedureCriteria;
import com.openlab.qualitos.quality.procedure.domain.ProcedureSection;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStatus;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStep;
import com.openlab.qualitos.quality.procedure.domain.ProcedureValidationException;
import com.openlab.qualitos.quality.procedure.domain.Revision;
import com.openlab.qualitos.quality.procedure.domain.SectionType;
import com.openlab.qualitos.quality.procedure.domain.Signatory;
import com.openlab.qualitos.quality.procedure.domain.SignatoryStatus;
import com.openlab.qualitos.quality.procedure.domain.SourceKind;
import com.openlab.qualitos.quality.procedure.domain.StepKind;
import com.openlab.qualitos.quality.procedure.domain.Turtle;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * La forme échangée avec l'écran. Une section garde le JSON de la maquette : ses
 * seuls champs de nature, à plat (les listes du diagramme tortue au niveau de la
 * section), les autres absents.
 */
public final class ProcedureWebDto {

    private ProcedureWebDto() {
    }

    // ---------- reçus ----------

    public record GeneratePayload(String organisation, UUID redacteurAccountId, String pilotFunction,
                                  String category, String subcategory, String type, String detail, String sector,
                                  List<String> referentials, String context, GenerationMode mode,
                                  String language) {
        ProcedureDto.GenerateCommand toCommand() {
            return new ProcedureDto.GenerateCommand(organisation, redacteurAccountId, pilotFunction, category,
                    subcategory, type, detail, sector, referentials, context, mode, language);
        }
    }

    /** {@code lockVersion} : la version lue par l'écran, exigée ; une copie périmée reçoit 409. */
    public record ContentPayload(String titre, String organisation, String code, String dateApplication,
                                 List<SectionPayload> sections, String motif, Long lockVersion) {
        ProcedureDto.ContentCommand toCommand() {
            if (sections == null) {
                throw new ProcedureValidationException("Le document doit compter au moins une section.");
            }
            if (lockVersion == null) {
                throw new ProcedureValidationException("Version de la procédure manquante : rechargez-la.");
            }
            return new ProcedureDto.ContentCommand(titre, organisation, code, dateApplication,
                    sections.stream().map(SectionPayload::toDomain).toList(), motif, lockVersion);
        }
    }

    public record AiEditPayload(String instruction) {
    }

    public record AddSectionPayload(String optionCode, String name, String description, boolean useAi) {
        ProcedureDto.AddSectionCommand toCommand() {
            return new ProcedureDto.AddSectionCommand(optionCode, name, description, useAi);
        }
    }

    public record MessagePayload(String message) {
    }

    public record SignatoryPayload(UUID id, UUID accountId, String functionCode, boolean required) {
    }

    public record SignatoriesPayload(List<SignatoryPayload> signatories) {
        List<ProcedureDto.SignatoryCommand> toCommands() {
            return signatories == null ? List.of() : signatories.stream()
                    .map(s -> s == null ? null
                            : new ProcedureDto.SignatoryCommand(s.id(), s.accountId(), s.functionCode(), s.required()))
                    .toList();
        }
    }

    public record SignPayload(String typedName, boolean certified, String contentHash) {
        ProcedureDto.SignCommand toCommand() {
            return new ProcedureDto.SignCommand(typedName, certified, contentHash);
        }
    }

    public record PublishPayload(UUID processId) {
    }

    // ---------- sections (reçues et rendues) ----------

    public record StepPayload(String activite, String responsable, String type, int non, String description,
                              String entree, String sortie, String enregistrement) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SectionPayload(String id, String titre, String type, List<String> paras, List<String> items,
                                 List<String> cols, List<List<String>> rows, String declencheur,
                                 List<StepPayload> steps, List<String> entrees, List<String> sorties,
                                 List<String> ressources, List<String> methodes, List<String> competences) {

        ProcedureSection toDomain() {
            SectionType t = SectionType.fromJson(type);
            List<ProcedureStep> s = steps == null ? null : steps.stream()
                    .map(x -> new ProcedureStep(x.activite(), x.responsable(), StepKind.fromJson(x.type()), x.non(),
                            x.description(), x.entree(), x.sortie(), x.enregistrement()))
                    .toList();
            Turtle turtle = t == SectionType.TURTLE ? new Turtle(entrees, sorties, ressources, methodes, competences)
                    : null;
            return new ProcedureSection(id, titre, t, paras, items, cols, rows, declencheur, s, turtle);
        }

        static SectionPayload of(ProcedureSection s) {
            SectionType t = s.type();
            Turtle u = s.turtle();
            return new SectionPayload(s.id(), s.titre(), t.json(),
                    t == SectionType.TEXT ? s.paras() : null,
                    t == SectionType.LIST ? s.items() : null,
                    t == SectionType.TABLE ? s.cols() : null,
                    t == SectionType.TABLE ? s.rows() : null,
                    t == SectionType.STEPS ? s.declencheur() : null,
                    t == SectionType.STEPS ? s.steps().stream().map(x -> new StepPayload(x.activite(),
                            x.responsable(), x.type().json(), x.non(), x.description(), x.entree(), x.sortie(),
                            x.enregistrement())).toList() : null,
                    u == null ? null : u.entrees(), u == null ? null : u.sorties(),
                    u == null ? null : u.ressources(), u == null ? null : u.methodes(),
                    u == null ? null : u.competences());
        }
    }

    // ---------- rendus ----------

    public record Person(UUID accountId, String displayName, String email) {
    }

    public record CriteriaView(Person redacteur, Option pilotFunction, Option category, Option subcategory,
                               Option type, Option detail, Option sector, List<Option> referentials,
                               String context, String language) {
        static CriteriaView of(ProcedureCriteria c) {
            Person redacteur = c.redacteurAccountId() == null ? null
                    : new Person(c.redacteurAccountId(), blankToNull(c.redacteurName()), blankToNull(c.redacteurEmail()));
            return new CriteriaView(redacteur, new Option(c.pilotFunction().code(), c.pilotFunctionText()),
                    new Option(c.category().code(), c.category().label()),
                    c.subcategory(), new Option(c.type().name(), c.type().label()),
                    new Option(c.detail().name(), c.detail().label()), c.sector(), c.referentials(), c.context(),
                    c.language().code());
        }
    }

    public record SourceView(SourceKind kind, String title, String reference, String excerpt) {
        static SourceView of(AiSource s) {
            return new SourceView(s.kind(), s.title(), s.reference(), s.excerpt());
        }
    }

    public record RevisionView(String version, LocalDate date, String nature, String auteur) {
        static RevisionView of(Revision r) {
            return new RevisionView(r.version(), r.date(), r.nature(), r.auteur());
        }
    }

    public record SignatoryView(UUID id, UUID accountId, String displayName, String email, Option function,
                                boolean pilot, boolean required, SignatoryStatus status, Instant signedAt,
                                String hash) {
        static SignatoryView of(Signatory s) {
            return new SignatoryView(s.id(), s.accountId(), blankToNull(s.displayName()), blankToNull(s.email()),
                    s.function(), s.pilot(), s.required(), s.status(), s.signedAt(), s.hash());
        }
    }

    public record JournalView(Instant at, String actorName, String message) {
        static JournalView of(JournalEntry j) {
            return new JournalView(j.at(), j.actorName(), j.message());
        }
    }

    /**
     * La procédure telle que l'écran la montre (contrat REST de la fenêtre « Nouvelle procédure »).
     * {@code lockVersion} est renvoyée telle quelle avec la modification suivante du contenu.
     */
    public record View(UUID id, String code, String titre, String organisation, String dateApplication,
                       String version, ProcedureStatus status, GenerationMode mode, String contentHash,
                       CriteriaView criteria, List<SectionPayload> sections, List<String> notes,
                       List<SourceView> sources, List<RevisionView> revisions, List<SignatoryView> signatories,
                       List<JournalView> journal, UUID gedDocumentId, String gedDocumentCode, long lockVersion) {
        static View of(Procedure p) {
            return new View(p.id(), p.code(), p.titre(), p.organisation(), p.dateApplication(), p.version(),
                    p.status(), p.mode(), p.contentHash(), CriteriaView.of(p.criteria()),
                    p.sections().stream().map(SectionPayload::of).toList(), p.notes(),
                    p.sources().stream().map(SourceView::of).toList(),
                    p.revisions().stream().map(RevisionView::of).toList(),
                    p.signatories().stream().map(SignatoryView::of).toList(),
                    p.journal().stream().map(JournalView::of).toList(), p.gedDocumentId(), p.gedDocumentCode(),
                    p.lockVersion());
        }
    }

    /** Le refus d'une génération en échec, sous la forme d'un problème : type, statut, message. */
    public record GenerationErrorView(String type, int status, String detail) {
    }

    /**
     * L'état d'une génération par l'IA : EN_COURS, TERMINEE avec la procédure créée,
     * ou ECHEC avec son refus. Les champs sans objet sont absents. {@code deadlineAt} est
     * l'échéance de la tâche : passée, une tâche encore en cours est lue en ECHEC. L'écran
     * en tire la durée de son attente.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record GenerationView(UUID id, GenerationStatus status, UUID procedureId, GenerationErrorView error,
                                 Instant startedAt, Instant deadlineAt, Instant finishedAt) {
        static GenerationView of(GenerationJob j) {
            GenerationFailure f = j.failure();
            return new GenerationView(j.id(), j.status(), j.procedureId(),
                    f == null ? null : new GenerationErrorView(f.type(), f.status(), f.detail()),
                    j.startedAt(), j.deadline(), j.finishedAt());
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }
}
