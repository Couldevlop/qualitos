package com.openlab.qualitos.quality.procedure.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.procedure.domain.AiSource;
import com.openlab.qualitos.quality.procedure.domain.GenerationMode;
import com.openlab.qualitos.quality.procedure.domain.JournalEntry;
import com.openlab.qualitos.quality.procedure.domain.Procedure;
import com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog;
import com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.Option;
import com.openlab.qualitos.quality.procedure.domain.ProcedureCriteria;
import com.openlab.qualitos.quality.procedure.domain.ProcedureSection;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStatus;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStep;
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
 * L'agrégat vers la ligne et retour. Les listes sont écrites en JSON sous une forme
 * propre à la persistance (les records ci-dessous), jamais en sérialisant le domaine
 * tel quel : renommer un champ du domaine ne doit pas rendre illisibles les
 * procédures déjà enregistrées.
 *
 * <p>Les critères sont gardés par leurs CODES et relus dans les listes fermées.
 */
public final class ProcedureMapper {

    record CriteriaJson(String organisation, UUID redacteurAccountId, String redacteurName,
                        String redacteurEmail, String pilotFunction, String category, String subcategory,
                        String type, String detail, String sector, List<String> referentials, String context,
                        String language) {
    }

    record StepJson(String activite, String responsable, String type, int non, String description,
                    String entree, String sortie, String enregistrement) {
    }

    record SectionJson(String id, String titre, String type, List<String> paras, List<String> items,
                       List<String> cols, List<List<String>> rows, String declencheur, List<StepJson> steps,
                       List<String> entrees, List<String> sorties, List<String> ressources,
                       List<String> methodes, List<String> competences) {
    }

    record SourceJson(String kind, String title, String reference, String excerpt) {
    }

    record RevisionJson(String version, String date, String nature, String auteur) {
    }

    record SignatoryJson(UUID id, UUID accountId, String displayName, String email, String function,
                         boolean pilot, boolean required, String status, String signedAt, String hash) {
    }

    record JournalJson(String at, String actorName, String message) {
    }

    private final ObjectMapper json;

    public ProcedureMapper(ObjectMapper json) {
        this.json = json;
    }

    public void copyToEntity(Procedure p, ProcedureJpaEntity e) {
        e.setId(p.id());
        e.setTenantId(p.tenantId());
        e.setCode(p.code());
        e.setTitre(p.titre());
        e.setOrganisation(p.organisation());
        e.setDateApplication(p.dateApplication());
        e.setVersion(p.version());
        e.setStatus(p.status().name());
        e.setMode(p.mode().name());
        ProcedureCriteria c = p.criteria();
        e.setCriteriaJson(write(new CriteriaJson(c.organisation(), c.redacteurAccountId(), c.redacteurName(),
                c.redacteurEmail(), c.pilotFunction().code(), c.category().code(), c.subcategory().code(),
                c.type().name(), c.detail().name(), c.sector().code(),
                c.referentials().stream().map(Option::code).toList(), c.context(), c.language().code())));
        e.setSectionsJson(write(p.sections().stream().map(ProcedureMapper::section).toList()));
        e.setNotesJson(write(p.notes()));
        e.setSourcesJson(write(p.sources().stream()
                .map(s -> new SourceJson(s.kind().name(), s.title(), s.reference(), s.excerpt())).toList()));
        e.setRevisionsJson(write(p.revisions().stream()
                .map(r -> new RevisionJson(r.version(), r.date() == null ? null : r.date().toString(), r.nature(),
                        r.auteur())).toList()));
        e.setSignatoriesJson(write(p.signatories().stream()
                .map(s -> new SignatoryJson(s.id(), s.accountId(), s.displayName(), s.email(), s.function().code(),
                        s.pilot(), s.required(), s.status().name(),
                        s.signedAt() == null ? null : s.signedAt().toString(), s.hash())).toList()));
        e.setJournalJson(write(p.journal().stream()
                .map(j -> new JournalJson(j.at().toString(), j.actorName(), j.message())).toList()));
        e.setContentHash(p.contentHash());
        e.setSealSignature(p.sealSignature());
        e.setAnchorTxRef(p.anchorTxRef());
        e.setSealedHash(p.sealedHash());
        e.setGedDocumentId(p.gedDocumentId());
        e.setGedDocumentCode(p.gedDocumentCode());
        e.setGedPublishedVersion(p.gedPublishedVersion());
        e.setCreatedBy(p.createdBy());
        e.setCreatedAt(p.createdAt());
        e.setUpdatedAt(p.updatedAt());
    }

    public Procedure toDomain(ProcedureJpaEntity e) {
        CriteriaJson c = read(e.getCriteriaJson(), new TypeReference<>() {
        });
        ProcedureCriteria criteria = ProcedureCriteria.fromCodes(c.organisation(), c.redacteurAccountId(),
                c.redacteurName(), c.redacteurEmail(), c.pilotFunction(), c.category(), c.subcategory(), c.type(),
                c.detail(), c.sector(), c.referentials(), c.context(), c.language());
        List<ProcedureSection> sections = this.<List<SectionJson>>read(e.getSectionsJson(), new TypeReference<>() {
        }).stream().map(ProcedureMapper::section).toList();
        List<String> notes = read(e.getNotesJson(), new TypeReference<>() {
        });
        List<AiSource> sources = this.<List<SourceJson>>read(e.getSourcesJson(), new TypeReference<>() {
        }).stream().map(s -> new AiSource(SourceKind.valueOf(s.kind()), s.title(), s.reference(), s.excerpt()))
                .toList();
        List<Revision> revisions = this.<List<RevisionJson>>read(e.getRevisionsJson(), new TypeReference<>() {
        }).stream().map(r -> new Revision(r.version(), r.date() == null ? null : LocalDate.parse(r.date()),
                r.nature(), r.auteur())).toList();
        List<Signatory> signatories = this.<List<SignatoryJson>>read(e.getSignatoriesJson(),
                new TypeReference<>() {
                }).stream().map(ProcedureMapper::signatory).toList();
        List<JournalEntry> journal = this.<List<JournalJson>>read(e.getJournalJson(), new TypeReference<>() {
        }).stream().map(j -> new JournalEntry(Instant.parse(j.at()), j.actorName(), j.message())).toList();
        return new Procedure(e.getId(), e.getTenantId(), e.getCode(), e.getTitre(), e.getOrganisation(),
                e.getDateApplication(), e.getVersion(), ProcedureStatus.valueOf(e.getStatus()),
                GenerationMode.valueOf(e.getMode()), criteria, sections, notes, sources, revisions, signatories,
                journal, e.getContentHash(), e.getSealSignature(), e.getAnchorTxRef(), e.getSealedHash(),
                e.getGedDocumentId(), e.getGedDocumentCode(), e.getGedPublishedVersion(), e.getCreatedBy(),
                e.getCreatedAt(), e.getUpdatedAt(), e.getLockVersion() == null ? 0L : e.getLockVersion());
    }

    static SectionJson section(ProcedureSection s) {
        Turtle t = s.turtle();
        return new SectionJson(s.id(), s.titre(), s.type().json(), s.paras(), s.items(), s.cols(), s.rows(),
                s.declencheur(), s.steps().stream().map(x -> new StepJson(x.activite(), x.responsable(),
                x.type().json(), x.non(), x.description(), x.entree(), x.sortie(), x.enregistrement())).toList(),
                t == null ? null : t.entrees(), t == null ? null : t.sorties(), t == null ? null : t.ressources(),
                t == null ? null : t.methodes(), t == null ? null : t.competences());
    }

    static ProcedureSection section(SectionJson s) {
        SectionType type = SectionType.fromJson(s.type());
        List<ProcedureStep> steps = s.steps() == null ? null : s.steps().stream()
                .map(x -> new ProcedureStep(x.activite(), x.responsable(), StepKind.fromJson(x.type()), x.non(),
                        x.description(), x.entree(), x.sortie(), x.enregistrement())).toList();
        Turtle turtle = type == SectionType.TURTLE
                ? new Turtle(s.entrees(), s.sorties(), s.ressources(), s.methodes(), s.competences()) : null;
        return new ProcedureSection(s.id(), s.titre(), type, s.paras(), s.items(), s.cols(), s.rows(),
                s.declencheur(), steps, turtle);
    }

    private static Signatory signatory(SignatoryJson s) {
        Option function = ProcedureCatalog.signatoryFunction(s.function())
                .orElseThrow(() -> new IllegalStateException("Fonction de signataire inconnue : " + s.function()));
        return new Signatory(s.id(), s.accountId(), s.displayName(), s.email(), function, s.pilot(), s.required(),
                SignatoryStatus.valueOf(s.status()), s.signedAt() == null ? null : Instant.parse(s.signedAt()),
                s.hash());
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Sérialisation de la procédure impossible", ex);
        }
    }

    private <T> T read(String value, TypeReference<T> type) {
        try {
            return json.readValue(value, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Procédure enregistrée illisible", ex);
        }
    }
}
