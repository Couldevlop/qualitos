package com.openlab.qualitos.quality.procedure.domain;

import com.openlab.qualitos.quality.procedure.domain.ProcedureCatalog.Option;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Une procédure rédigée avec l'assistant, du brouillon à l'approbation.
 *
 * <p>Les règles de la maquette vivent ici, pas dans le service :
 * <ul>
 *   <li>toute modification du contenu invalide la validation et les signatures ;
 *       après approbation, elle ouvre la version mineure suivante en brouillon ;</li>
 *   <li>les signatures ne se demandent que sur un brouillon validé ;</li>
 *   <li>seul le compte désigné signe, en recopiant son nom et en certifiant, sur
 *       l'empreinte du texte qu'il a lu ;</li>
 *   <li>la procédure est approuvée quand le pilote et tous les signataires
 *       obligatoires ont signé : elle passe alors à la version majeure suivante.</li>
 * </ul>
 */
public final class Procedure {

    public static final String STALE_COPY = "La procédure a changé entre-temps : rechargez-la avant de reprendre.";
    /** La GED range un titre en 255 caractères au plus : une procédure versée y garde le sien. */
    static final int TITRE_MAX = 255;
    static final int MAX_SECTIONS = 40;
    static final int MAX_SIGNATORIES = 20;

    private final UUID id;
    private final UUID tenantId;
    private String code;
    private String titre;
    private String organisation;
    private String dateApplication;
    private String version;
    private ProcedureStatus status;
    private final GenerationMode mode;
    private final ProcedureCriteria criteria;
    private List<ProcedureSection> sections;
    private final List<String> notes;
    private final List<AiSource> sources;
    private final List<Revision> revisions;
    private final List<Signatory> signatories;
    private final List<JournalEntry> journal;
    private String contentHash;
    private String sealSignature;
    private String anchorTxRef;
    private String sealedHash;
    private UUID gedDocumentId;
    private String gedDocumentCode;
    private String gedPublishedVersion;
    private final UUID createdBy;
    private final Instant createdAt;
    private Instant updatedAt;
    private final long lockVersion;

    /** Réhydratation depuis la persistance : aucune règle rejouée, l'état est repris tel quel. */
    public Procedure(UUID id, UUID tenantId, String code, String titre, String organisation,
                     String dateApplication, String version, ProcedureStatus status, GenerationMode mode,
                     ProcedureCriteria criteria, List<ProcedureSection> sections, List<String> notes,
                     List<AiSource> sources, List<Revision> revisions, List<Signatory> signatories,
                     List<JournalEntry> journal, String contentHash, String sealSignature,
                     String anchorTxRef, String sealedHash, UUID gedDocumentId, String gedDocumentCode,
                     String gedPublishedVersion, UUID createdBy, Instant createdAt, Instant updatedAt,
                     long lockVersion) {
        this.id = Objects.requireNonNull(id);
        this.tenantId = Objects.requireNonNull(tenantId);
        this.code = code;
        this.titre = titre;
        this.organisation = organisation;
        this.dateApplication = dateApplication;
        this.version = version;
        this.status = status;
        this.mode = mode;
        this.criteria = criteria;
        this.sections = new ArrayList<>(sections);
        this.notes = new ArrayList<>(notes);
        this.sources = new ArrayList<>(sources);
        this.revisions = new ArrayList<>(revisions);
        this.signatories = new ArrayList<>(signatories);
        this.journal = new ArrayList<>(journal);
        this.contentHash = contentHash;
        this.sealSignature = sealSignature;
        this.anchorTxRef = anchorTxRef;
        this.sealedHash = sealedHash;
        this.gedDocumentId = gedDocumentId;
        this.gedDocumentCode = gedDocumentCode;
        this.gedPublishedVersion = gedPublishedVersion;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.lockVersion = lockVersion;
    }

    /**
     * Le premier brouillon, version 0.1, avec le pilote pour premier signataire.
     *
     * @throws ProcedureValidationException si la description du processus n'a aucune étape
     */
    public static Procedure draft(UUID id, UUID tenantId, String code, String titre, GenerationMode mode,
                                  ProcedureCriteria criteria, List<ProcedureSection> sections,
                                  List<String> notes, List<AiSource> sources, UUID createdBy,
                                  String actorName, Instant now, LocalDate today) {
        boolean hasSteps = sections.stream()
                .anyMatch(s -> s.type() == SectionType.STEPS && !s.steps().isEmpty());
        if (!hasSteps) {
            throw new ProcedureValidationException("Aucune étape reçue.");
        }
        checkStructure(sections);
        String t = ProcedureText.clean(titre, TITRE_MAX, "titre");
        String org = criteria.organisation().isEmpty() ? ProcedureLabel.VOTRE_ORGANISATION.in(criteria.language())
                : criteria.organisation();
        Procedure p = new Procedure(id, tenantId, ProcedureText.clean(code, 64, "code"),
                t.isEmpty() ? criteria.subcategory().label() : t, org,
                ProcedureLabel.A_DEFINIR.in(criteria.language()),
                DocumentVersionNumber.FIRST, ProcedureStatus.BROUILLON, mode, criteria, sections,
                ProcedureText.cleanAll(notes, ProcedureText.CELL, "note"), sources == null ? List.of() : sources,
                List.of(), List.of(Signatory.pilotFor(criteria.pilotFunction())), List.of(), null,
                null, null, null, null, null, null, createdBy, now, now, 0L);
        p.revisions.add(new Revision(DocumentVersionNumber.FIRST, today,
                mode == GenerationMode.LOCAL ? "Création (modèle local)"
                        : ProcedureLabel.CREATION.in(criteria.language()),
                criteria.redacteurText()));
        p.log(now, actorName, mode == GenerationMode.LOCAL
                ? "Brouillon créé à partir du modèle local." : "Brouillon généré par l’IA.");
        p.contentHash = ContentFingerprint.of(p.titre, p.sections);
        return p;
    }

    // ---------- contenu ----------

    /**
     * Le verrou optimiste vu du client : la copie sur laquelle il a travaillé doit être
     * la dernière enregistrée. Sinon deux rédacteurs s'écraseraient en silence.
     *
     * @throws ProcedureStateException si la procédure a changé depuis sa lecture
     */
    public void checkUnchangedSince(long readLockVersion) {
        if (readLockVersion != lockVersion) {
            throw new ProcedureStateException(STALE_COPY);
        }
    }

    /**
     * Remplace l'en-tête et les sections (édition en place, suppression, annulation
     * d'une suppression, section vide ajoutée).
     *
     * @return {@code false} si rien n'a changé — aucune ligne de journal, aucune
     *         invalidation, comme la maquette qui n'enregistre qu'un texte modifié
     */
    public boolean replaceContent(String newTitre, String newOrganisation, String newCode,
                                  String newDateApplication, List<ProcedureSection> newSections,
                                  String motif, String actorName, Instant now, LocalDate today) {
        checkStructure(newSections);
        String t = ProcedureText.clean(newTitre, TITRE_MAX, "titre");
        String o = ProcedureText.clean(newOrganisation, ProcedureText.TITLE, "organisation");
        String c = ProcedureText.clean(newCode, 64, "code");
        String d = ProcedureText.clean(newDateApplication, 64, "date d'application");
        if (t.isEmpty() || c.isEmpty()) {
            throw new ProcedureValidationException("Le titre et le code ne peuvent pas être vides.");
        }
        if (t.equals(titre) && o.equals(organisation) && c.equals(code) && d.equals(dateApplication)
                && newSections.equals(sections)) {
            return false;
        }
        titre = t;
        organisation = o;
        code = c;
        dateApplication = d;
        sections = new ArrayList<>(newSections);
        changed(ProcedureText.clean(motif, ProcedureText.MESSAGE, "motif").isEmpty()
                ? "texte modifié" : ProcedureText.clean(motif, ProcedureText.MESSAGE, "motif"),
                actorName, now, today);
        return true;
    }

    /** La section réécrite par l'IA, à la même place, sous le même identifiant et la même nature. */
    public void replaceSection(String sectionId, ProcedureSection rewritten, String instruction,
                               String actorName, Instant now, LocalDate today) {
        int idx = indexOf(sectionId);
        ProcedureSection current = sections.get(idx);
        if (!current.type().aiEditable()) {
            throw new ProcedureStateException("Cette section ne se réécrit pas avec l'IA.");
        }
        if (rewritten.type() != current.type()) {
            throw new ProcedureValidationException("La section réécrite doit garder sa nature.");
        }
        sections.set(idx, rewritten.withId(current.id()));
        changed("section « " + rewritten.titre() + " » modifiée par l’IA : "
                + ProcedureText.clean(instruction, ProcedureText.MESSAGE, "instruction"), actorName, now, today);
    }

    /** Ajoute une section avant l'historique des révisions. */
    public void addSection(ProcedureSection section, String actorName, Instant now, LocalDate today) {
        if (section.type().structural() || section.type() == SectionType.ORG) {
            throw new ProcedureValidationException("Cette nature de section ne s'ajoute pas.");
        }
        if (sections.size() >= MAX_SECTIONS) {
            throw new ProcedureValidationException("Trop de sections (" + MAX_SECTIONS + " au plus).");
        }
        if (sections.stream().anyMatch(s -> s.id().equals(section.id()))) {
            throw new ProcedureValidationException("Identifiant de section déjà utilisé.");
        }
        int hist = -1;
        for (int i = 0; i < sections.size(); i++) {
            if (sections.get(i).type() == SectionType.HIST) {
                hist = i;
                break;
            }
        }
        sections.add(hist < 0 ? sections.size() : hist, section);
        changed("section ajoutée : " + section.titre(), actorName, now, today);
    }

    private void changed(String why, String actorName, Instant now, LocalDate today) {
        if (status.invalidatedByChange()) {
            if (status == ProcedureStatus.APPROUVE) {
                openNextMinor(today);
            }
            status = ProcedureStatus.BROUILLON;
            signatories.forEach(Signatory::reset);
            log(now, actorName, "Contenu modifié (" + why + ") : validation et signatures invalidées.");
        } else {
            log(now, actorName, "Modification : " + why);
        }
        contentHash = ContentFingerprint.of(titre, sections);
        updatedAt = now;
    }

    private void openNextMinor(LocalDate today) {
        version = DocumentVersionNumber.nextMinor(version);
        revisions.add(new Revision(version, today, ProcedureLabel.MODIFICATION.in(criteria.language()),
                criteria.redacteurText()));
    }

    private static void checkStructure(List<ProcedureSection> list) {
        if (list == null || list.isEmpty() || list.size() > MAX_SECTIONS) {
            throw new ProcedureValidationException("Le document doit compter de 1 à " + MAX_SECTIONS + " sections.");
        }
        Set<String> ids = new HashSet<>();
        long hist = 0;
        long sig = 0;
        for (ProcedureSection s : list) {
            if (!ids.add(s.id())) {
                throw new ProcedureValidationException("Identifiant de section en double : " + s.id());
            }
            if (s.type() == SectionType.HIST) {
                hist++;
            }
            if (s.type() == SectionType.SIG) {
                sig++;
            }
        }
        if (hist != 1 || sig != 1) {
            throw new ProcedureValidationException(
                    "L'historique des révisions et l'approbation ne se suppriment pas.");
        }
    }

    private int indexOf(String sectionId) {
        for (int i = 0; i < sections.size(); i++) {
            if (sections.get(i).id().equals(sectionId)) {
                return i;
            }
        }
        throw new ProcedureValidationException("Section introuvable : " + sectionId);
    }

    public Optional<ProcedureSection> section(String sectionId) {
        return sections.stream().filter(s -> s.id().equals(sectionId)).findFirst();
    }

    // ---------- relecture ----------

    public void validate(String actorName, Instant now) {
        if (status != ProcedureStatus.BROUILLON && status != ProcedureStatus.MODIF) {
            throw new ProcedureStateException("Seul un brouillon se valide.");
        }
        status = ProcedureStatus.VALIDE;
        log(now, actorName, "Brouillon validé : prêt pour signature.");
        updatedAt = now;
    }

    public void requestModification(String message, String actorName, Instant now, LocalDate today) {
        String m = ProcedureText.clean(message, ProcedureText.MESSAGE, "demande de modification");
        if (m.isEmpty()) {
            throw new ProcedureValidationException("Décrivez ce qui doit changer.");
        }
        if (status == ProcedureStatus.APPROUVE) {
            // Une version approuvée ne se rouvre pas : la demande ouvre la version mineure
            // suivante, comme toute modification après approbation. La version approuvée
            // reste dans l'historique, avec son empreinte scellée et ancrée.
            openNextMinor(today);
        }
        status = ProcedureStatus.MODIF;
        signatories.forEach(Signatory::reset);
        log(now, actorName, "Demande de modification : " + m);
        updatedAt = now;
    }

    // ---------- signatures ----------

    /** Ce que la fenêtre envoie pour une ligne de signataire. */
    public record SignatoryDraft(UUID id, UUID accountId, String displayName, String email,
                                 Option function, boolean required) {
    }

    /**
     * Remplace les lignes encore modifiables. La première ligne reçue est celle du
     * pilote ; une ligne déjà sollicitée ou signée ne se retire ni ne se modifie.
     *
     * @throws ProcedureStateException une fois les signatures demandées ou la procédure
     *                                 approuvée : la table d'approbation exportée ne change
     *                                 plus sans une demande de modification, qui ouvre
     *                                 une nouvelle version et se journalise
     */
    public void replaceSignatories(List<SignatoryDraft> drafts, Instant now) {
        if (status == ProcedureStatus.SIGNATURE || status == ProcedureStatus.APPROUVE) {
            throw new ProcedureStateException(
                    "Les signataires ne changent plus une fois les signatures demandées : demandez une modification.");
        }
        if (drafts == null || drafts.isEmpty()) {
            throw new ProcedureValidationException("Le pilote est un signataire obligatoire.");
        }
        if (drafts.size() > MAX_SIGNATORIES) {
            throw new ProcedureValidationException("Trop de signataires (" + MAX_SIGNATORIES + " au plus).");
        }
        Signatory pilot = pilot();
        SignatoryDraft first = drafts.get(0);
        if (pilot.status() == SignatoryStatus.DRAFT) {
            pilot.designate(first.accountId(), first.displayName(), first.email(), pilot.function(), true);
        }
        List<Signatory> next = new ArrayList<>();
        next.add(pilot);
        signatories.stream()
                .filter(s -> !s.pilot() && s.status() != SignatoryStatus.DRAFT)
                .forEach(next::add);
        for (SignatoryDraft d : drafts.subList(1, drafts.size())) {
            if (d.function() == null) {
                throw new ProcedureValidationException("Fonction du signataire inconnue.");
            }
            Optional<Signatory> existing = d.id() == null ? Optional.empty()
                    : signatories.stream().filter(s -> s.id().equals(d.id()) && !s.pilot()).findFirst();
            if (existing.isPresent()) {
                Signatory s = existing.get();
                if (s.status() == SignatoryStatus.DRAFT) {
                    s.designate(d.accountId(), d.displayName(), d.email(), d.function(), d.required());
                    next.add(s);
                }
            } else {
                Signatory s = new Signatory(UUID.randomUUID(), null, "", "", d.function(), false,
                        d.required(), SignatoryStatus.DRAFT, null, null);
                s.designate(d.accountId(), d.displayName(), d.email(), d.function(), d.required());
                next.add(s);
            }
        }
        Set<UUID> accounts = new HashSet<>();
        for (Signatory s : next) {
            if (s.accountId() != null && !accounts.add(s.accountId())) {
                throw new ProcedureValidationException("Une même personne ne signe qu'une fois.");
            }
        }
        signatories.clear();
        signatories.addAll(next);
        updatedAt = now;
    }

    public void requestSignatures(String actorName, Instant now) {
        if (status != ProcedureStatus.VALIDE) {
            throw new ProcedureStateException("Validez d’abord le brouillon pour pouvoir demander les signatures.");
        }
        List<Signatory> drafts = signatories.stream().filter(s -> s.status() == SignatoryStatus.DRAFT).toList();
        if (drafts.isEmpty()) {
            throw new ProcedureStateException("Aucune signature à demander.");
        }
        if (drafts.stream().anyMatch(s -> s.accountId() == null || s.displayName().isEmpty())) {
            throw new ProcedureValidationException("Choisissez dans l'annuaire la personne de chaque signataire.");
        }
        drafts.forEach(Signatory::request);
        status = ProcedureStatus.SIGNATURE;
        log(now, actorName, "Signatures demandées à " + signatories.size() + " signataire(s).");
        updatedAt = now;
    }

    /**
     * Appose la signature d'un signataire.
     *
     * @return {@code true} si cette signature approuve la procédure
     */
    public boolean sign(UUID signatoryId, UUID actorAccountId, String typedName, boolean certified,
                        String presentedHash, Instant now, LocalDate today) {
        Signatory s = signatories.stream().filter(x -> x.id().equals(signatoryId)).findFirst()
                .orElseThrow(() -> new ProcedureValidationException("Signataire introuvable."));
        if (status != ProcedureStatus.SIGNATURE || s.status() != SignatoryStatus.REQUESTED) {
            throw new ProcedureStateException("Aucune signature n'est attendue de ce signataire.");
        }
        if (s.accountId() == null || !s.accountId().equals(actorAccountId)) {
            throw new ProcedureSignatureForbiddenException("Seul le signataire désigné peut apposer sa signature.");
        }
        String typed = typedName == null ? "" : typedName.strip();
        if (!certified || !typed.equalsIgnoreCase(s.displayName().strip())) {
            throw new ProcedureValidationException("Saisissez exactement le nom indiqué et cochez la case.");
        }
        if (presentedHash == null || !presentedHash.equals(contentHash)) {
            throw new ProcedureStaleContentException(
                    "Le document a changé depuis votre lecture : relisez-le avant de signer.");
        }
        s.sign(now, contentHash);
        log(now, s.displayName(), "Signé par " + s.displayName() + " (" + s.function().label() + ").");
        updatedAt = now;
        Signatory pilot = pilot();
        boolean allRequired = signatories.stream()
                .allMatch(x -> !x.required() || x.status() == SignatoryStatus.SIGNED);
        if (pilot.status() == SignatoryStatus.SIGNED && allRequired) {
            status = ProcedureStatus.APPROUVE;
            version = DocumentVersionNumber.nextMajor(version);
            revisions.add(new Revision(version, today, ProcedureLabel.APPROBATION.in(criteria.language()),
                    pilot.displayName()));
            log(now, s.displayName(), "Procédure approuvée : version " + version + ".");
            return true;
        }
        return false;
    }

    /** La preuve de l'approbation : signature hybride et ancrage de l'empreinte approuvée. */
    public void recordSeal(String signature, String txRef) {
        if (status != ProcedureStatus.APPROUVE) {
            throw new ProcedureStateException("Seule une procédure approuvée se scelle.");
        }
        sealSignature = signature;
        anchorTxRef = txRef;
        sealedHash = contentHash;
    }

    /** Le versement en GED d'une version approuvée, une seule fois par version. */
    public void checkPublishable() {
        if (status != ProcedureStatus.APPROUVE) {
            throw new ProcedureStateException("Seule une procédure approuvée se verse dans la GED.");
        }
        if (version.equals(gedPublishedVersion)) {
            throw new ProcedureStateException("Cette version est déjà versée dans la GED.");
        }
    }

    public void markPublished(UUID documentId, String documentCode, String actorName, Instant now) {
        checkPublishable();
        gedDocumentId = documentId;
        gedDocumentCode = documentCode;
        gedPublishedVersion = version;
        log(now, actorName, "Processus créé dans la GED : " + documentCode + " (version " + version + ").");
        updatedAt = now;
    }

    public Signatory pilot() {
        return signatories.stream().filter(Signatory::pilot).findFirst()
                .orElseThrow(() -> new ProcedureStateException("Le pilote manque à la liste des signataires."));
    }

    private void log(Instant at, String actorName, String message) {
        journal.add(0, new JournalEntry(at, actorName == null || actorName.isBlank() ? "—" : actorName, message));
    }

    public boolean approved() {
        return status == ProcedureStatus.APPROUVE;
    }

    public UUID id() { return id; }
    public UUID tenantId() { return tenantId; }
    public String code() { return code; }
    public String titre() { return titre; }
    public String organisation() { return organisation; }
    public String dateApplication() { return dateApplication; }
    public String version() { return version; }
    public ProcedureStatus status() { return status; }
    public GenerationMode mode() { return mode; }
    public ProcedureCriteria criteria() { return criteria; }
    public List<ProcedureSection> sections() { return List.copyOf(sections); }
    public List<String> notes() { return List.copyOf(notes); }
    public List<AiSource> sources() { return List.copyOf(sources); }
    public List<Revision> revisions() { return List.copyOf(revisions); }
    public List<Signatory> signatories() { return List.copyOf(signatories); }
    public List<JournalEntry> journal() { return List.copyOf(journal); }
    public String contentHash() { return contentHash; }
    public String sealSignature() { return sealSignature; }
    public String anchorTxRef() { return anchorTxRef; }
    public String sealedHash() { return sealedHash; }
    public UUID gedDocumentId() { return gedDocumentId; }
    public String gedDocumentCode() { return gedDocumentCode; }
    public String gedPublishedVersion() { return gedPublishedVersion; }
    public UUID createdBy() { return createdBy; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
    public long lockVersion() { return lockVersion; }
}
