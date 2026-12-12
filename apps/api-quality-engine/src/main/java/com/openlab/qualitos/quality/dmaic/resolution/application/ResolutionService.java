package com.openlab.qualitos.quality.dmaic.resolution.application;

import com.openlab.qualitos.quality.dmaic.resolution.domain.ActionCriticity;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ActionLine;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ActionNature;
import com.openlab.qualitos.quality.dmaic.resolution.domain.AnswerType;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ActionStatus;
import com.openlab.qualitos.quality.dmaic.resolution.domain.FailureType;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionContent;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionNotFoundException;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionSettings;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionSheet;
import com.openlab.qualitos.quality.dmaic.resolution.domain.ResolutionValidationException;
import com.openlab.qualitos.quality.dmaic.resolution.domain.SeverityLevel;
import com.openlab.qualitos.quality.dmaic.resolution.domain.SheetPhoto;
import com.openlab.qualitos.quality.dmaic.resolution.domain.SheetQuestion;
import com.openlab.qualitos.quality.dmaic.resolution.domain.SheetSection;
import com.openlab.qualitos.quality.dmaic.resolution.domain.WhyBranch;
import com.openlab.qualitos.quality.dmaic.resolution.domain.WhyChain;
import com.openlab.qualitos.quality.nonconformity.storage.UploadedBinaryGuard;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * La fiche de résolution DMAIC (classeur « DMAIC Résolution de Problème ») et
 * son paramétrage par client.
 *
 * <p>Classe simple, sans Spring : le câblage est dans l'infrastructure, les
 * transactions sur le contrôleur.
 */
public class ResolutionService {

    private final ResolutionPorts.Context context;
    private final ResolutionPorts.Projects projects;
    private final ResolutionPorts.Sheets sheets;
    private final ResolutionPorts.Settings settingsStore;
    private final ResolutionPorts.Photos photos;
    private final ResolutionPorts.PhotoStorage storage;
    private final ResolutionPorts.Ishikawas ishikawas;
    private final ResolutionPorts.Capas capas;
    private final ResolutionPorts.Audit audit;
    private final ResolutionPorts.ClaimReportRenderer renderer;
    private final Clock clock;

    @SuppressWarnings("java:S107") // un port par responsabilité : c'est le prix de l'isolation
    public ResolutionService(ResolutionPorts.Context context, ResolutionPorts.Projects projects,
                             ResolutionPorts.Sheets sheets, ResolutionPorts.Settings settingsStore,
                             ResolutionPorts.Photos photos, ResolutionPorts.PhotoStorage storage,
                             ResolutionPorts.Ishikawas ishikawas, ResolutionPorts.Capas capas,
                             ResolutionPorts.Audit audit,
                             ResolutionPorts.ClaimReportRenderer renderer, Clock clock) {
        this.context = context;
        this.projects = projects;
        this.sheets = sheets;
        this.settingsStore = settingsStore;
        this.photos = photos;
        this.storage = storage;
        this.ishikawas = ishikawas;
        this.capas = capas;
        this.audit = audit;
        this.renderer = renderer;
        this.clock = clock;
    }

    // ---------- paramétrage ----------

    public ResolutionDto.SettingsView settings() {
        return view(settingsOf(context.requireTenantId()));
    }

    public ResolutionDto.SettingsView replaceSettings(List<SheetQuestion> questions, List<FailureType> failureTypes,
                                                      List<SeverityLevel> severities) {
        UUID tenant = context.requireTenantId();
        UUID actor = context.requireActorId();
        ResolutionSettings settings = ResolutionSettings.configured(questions, failureTypes, severities);
        settingsStore.save(tenant, settings, actor, clock.instant());
        audit.settingsReplaced(tenant, settings, actor);
        return view(settings);
    }

    public ResolutionDto.SettingsView resetSettings() {
        UUID tenant = context.requireTenantId();
        UUID actor = context.requireActorId();
        settingsStore.reset(tenant);
        audit.settingsReset(tenant, actor);
        return view(ResolutionSettings.platformDefaults());
    }

    // ---------- fiche ----------

    public ResolutionDto.SheetView sheet(UUID projectId) {
        UUID tenant = context.requireTenantId();
        ResolutionPorts.ProjectHeader project = project(tenant, projectId);
        ResolutionSettings settings = settingsOf(tenant);
        return sheets.findByProject(tenant, projectId)
                .map(s -> view(project, s, true, settings, tenant))
                .orElseGet(() -> view(project, ResolutionSheet.blank(tenant, projectId, null, null), false,
                        settings, tenant));
    }

    public ResolutionDto.SheetView save(UUID projectId, ResolutionContent saisie) {
        UUID tenant = context.requireTenantId();
        UUID actor = context.requireActorId();
        ResolutionPorts.ProjectHeader project = project(tenant, projectId);
        ResolutionSettings settings = settingsOf(tenant);
        if (saisie.ishikawaId() != null && !ishikawas.exists(tenant, saisie.ishikawaId())) {
            throw new ResolutionValidationException("ishikawaId", "Unknown Ishikawa diagram");
        }
        Instant now = clock.instant();
        ResolutionSheet sheet = sheets.findByProject(tenant, projectId)
                .orElseGet(() -> ResolutionSheet.blank(tenant, projectId, actor, now));
        sheet.revise(saisie, settings, now);
        ResolutionSheet saved = sheets.save(sheet);
        audit.sheetSaved(saved, actor);
        // CLÔTURE AUTOMATIQUE : dès que la fiche ne retient plus rien —
        // questionnaire complet, actions toutes à 100 % —, le projet est clos
        // sans qu'il faille revenir sur la charte cliquer « avancer ». La
        // condition est exactement celle qu'un passage manuel devait déjà
        // franchir (`completionBlockers`) : rien ne se clôt plus tôt
        // qu'avant, c'est la main de trop qui disparaît. Le projet mis en
        // attente ou annulé n'est pas touché.
        if (completionBlockers(settings, reconciled(tenant, project, saved.getContent())).isEmpty()) {
            projects.completeIfSettled(tenant, projectId, now);
        }
        return view(project, saved, true, settings, tenant);
    }

    // ---------- photos ----------

    /**
     * Verse une photo sur un emplacement ; une photo déjà présente y est
     * remplacée. La ligne est écrite avant le binaire : si le dépôt échoue, la
     * transaction annule la ligne et rien d'orphelin ne reste en base.
     */
    public ResolutionDto.PhotoView uploadPhoto(UUID projectId, int slot, String contentType, byte[] content,
                                               String remark) {
        return uploadPhoto(projectId, slot, contentType, content, remark, null);
    }

    /**
     * Comme {@link #uploadPhoto(UUID, int, String, byte[], String)} ; sans remarque,
     * une pièce jointe de phase prend le nom (assaini) du fichier déposé, pour qu'on
     * la reconnaisse dans la liste.
     */
    public ResolutionDto.PhotoView uploadPhoto(UUID projectId, int slot, String contentType, byte[] content,
                                               String remark, String fileName) {
        UUID tenant = context.requireTenantId();
        UUID actor = context.requireActorId();
        project(tenant, projectId);
        SheetPhoto.checkSlot(slot);
        if (content == null || content.length == 0) {
            throw new ResolutionValidationException("file", "Empty photo");
        }
        if (content.length > SheetPhoto.MAX_SIZE_BYTES) {
            throw new ResolutionValidationException("file",
                    "A photo is at most " + (SheetPhoto.MAX_SIZE_BYTES / (1024 * 1024)) + " MB");
        }
        String type = UploadedBinaryGuard.normalizeType(contentType);
        String extension = UploadedBinaryGuard.extensionOf(SheetPhoto.typesFor(slot), type);
        if (extension == null) {
            throw new ResolutionValidationException("file", SheetPhoto.isAttachmentSlot(slot)
                    ? "Allowed attachment types: JPEG, PNG, GIF, WEBP, PDF, DOCX, XLSX, PPTX"
                    : "Allowed photo types: JPEG, PNG, GIF, WEBP");
        }
        if (!UploadedBinaryGuard.magicBytesMatch(type, content)) {
            throw new ResolutionValidationException("file", "The file content does not match its declared type");
        }
        String cleanRemark = SheetPhoto.cleanRemark(remark);
        if (cleanRemark == null && SheetPhoto.isAttachmentSlot(slot)) {
            cleanRemark = SheetPhoto.cleanRemark(UploadedBinaryGuard.sanitizeFilename(fileName));
        }
        photos.find(tenant, projectId, slot).ifPresent(previous -> {
            photos.delete(previous);
            storage.delete(previous.objectKey());
            audit.photoRemoved(previous, actor);
        });
        String key = "tenants/" + tenant + "/dmaic/" + projectId + "/" + UUID.randomUUID() + "." + extension;
        SheetPhoto saved = photos.save(new SheetPhoto(null, tenant, projectId, slot, key, type, content.length,
                cleanRemark, actor, clock.instant()));
        storage.put(key, type, content);
        audit.photoAdded(saved, actor);
        return photoView(saved);
    }

    public ResolutionDto.PhotoView updateRemark(UUID projectId, int slot, String remark) {
        UUID tenant = context.requireTenantId();
        project(tenant, projectId);
        SheetPhoto.checkSlot(slot);
        SheetPhoto photo = photo(tenant, projectId, slot);
        return photoView(photos.save(photo.withRemark(remark)));
    }

    public void deletePhoto(UUID projectId, int slot) {
        UUID tenant = context.requireTenantId();
        UUID actor = context.requireActorId();
        project(tenant, projectId);
        SheetPhoto.checkSlot(slot);
        SheetPhoto photo = photo(tenant, projectId, slot);
        photos.delete(photo);
        storage.delete(photo.objectKey());
        audit.photoRemoved(photo, actor);
    }

    // ---------- complétude d'une phase ----------

    /**
     * Ce qui manque encore aux parties de la fiche que couvre une phase : chaque
     * question sans réponse et chaque synthèse vide, par son libellé. Toutes les
     * questions d'une phase doivent être répondues pour passer à la suivante.
     */
    public List<String> missing(UUID projectId, List<SheetSection> sections) {
        UUID tenant = context.requireTenantId();
        project(tenant, projectId);
        ResolutionContent c = sheets.findByProject(tenant, projectId)
                .map(ResolutionSheet::getContent)
                .orElseGet(ResolutionContent::empty);
        return missing(settingsOf(tenant), c, sections);
    }

    /**
     * Ce qui empêche de clore le projet : la fiche ENTIÈRE doit être renseignée,
     * et chaque action — plan d'amélioration comme confinement — être à 100 %.
     *
     * <p>On lit la fiche enregistrée, jamais un brouillon : ce qui n'est pas
     * enregistré n'existe pas pour l'auditeur.
     */
    public List<String> completionBlockers(UUID projectId) {
        UUID tenant = context.requireTenantId();
        ResolutionPorts.ProjectHeader project = project(tenant, projectId);
        ResolutionContent c = reconciled(tenant, project, sheets.findByProject(tenant, projectId)
                .map(ResolutionSheet::getContent)
                .orElseGet(ResolutionContent::empty));
        return completionBlockers(settingsOf(tenant), c);
    }

    static List<String> completionBlockers(ResolutionSettings settings, ResolutionContent c) {
        List<String> raisons = new ArrayList<>(missing(settings, c, List.of(SheetSection.values())));
        if (c.actions().isEmpty()) {
            raisons.add("Aucune action : un problème ne se clôt pas sans action");
            return raisons;
        }
        for (ActionLine a : c.actions()) {
            if (a.percent() < 100) {
                raisons.add("Action à " + a.percent() + " % : « " + intitule(a) + " »");
            }
        }
        return raisons;
    }

    /** De quoi reconnaître l'action dans le message, sans noyer le lecteur. */
    private static String intitule(ActionLine a) {
        String texte = a.action() == null || a.action().isBlank() ? "sans intitulé" : a.action().strip();
        return texte.length() > 80 ? texte.substring(0, 79) + "…" : texte;
    }

    static List<String> missing(ResolutionSettings settings, ResolutionContent c, List<SheetSection> sections) {
        List<String> manque = new ArrayList<>();
        for (SheetSection section : sections) {
            for (SheetQuestion q : settings.questions()) {
                String value = c.answers().get(q.code());
                if (q.section() == section && (value == null || value.isBlank())) {
                    manque.add(q.label());
                }
            }
            String synthese = switch (section) {
                // TROIS SYNTHESES NE FERMENT PAS LA PORTE. Chacune reste a la
                // fiche et au rapport ; aucune n'empeche d'avancer.
                //
                // « Synthese des mesures » : la phase Mesurer se tient par ses
                // releves, et la synthese se redige une fois les mesures acquises.
                //
                // « Solutions retenues » : la phase Ameliorer se tient par son
                // PLAN D'ACTIONS, qui dit deja ce qui est fait, par qui et pour
                // quand. Exiger en plus une redaction libre faisait recopier le
                // plan en prose -- une seconde ecriture de la meme chose, qui
                // diverge des que le plan evolue.
                //
                // « Plan de surveillance » : la phase Controler porte deja la
                // question « Un plan de surveillance a-t-il ete developpe ? ».
                // Un cadre obligatoire par-dessus posait deux fois la meme
                // question, et bloquait celui qui avait repondu « non applicable ».
                case MEASURE, IMPROVE, CONTROL -> "-";
                case CONTAIN -> c.containmentMeasures();
                case ANALYZE -> c.rootCause();
                case DEFINE -> "-";
            };
            // Le confinement se tient par sa synthèse ou par une action de confinement.
            boolean confine = section == SheetSection.CONTAIN
                    && c.actions().stream().anyMatch(ActionLine::containment);
            if ((synthese == null || synthese.isBlank()) && !confine) {
                manque.add(SUMMARY_LABELS.get(section));
            }
        }
        return manque;
    }

    private static final Map<SheetSection, String> SUMMARY_LABELS = Map.of(
            SheetSection.MEASURE, "Synthèse des mesures",
            SheetSection.CONTAIN, "Action de confinement",
            SheetSection.ANALYZE, "Cause racine",
            SheetSection.IMPROVE, "Solutions retenues",
            SheetSection.CONTROL, "Plan de surveillance");

    // ---------- rapport client ----------

    /**
     * Le rapport d'action corrective client.
     *
     * <p>Il reprend toutes les questions du catalogue, étape par étape, dans
     * l'ordre du catalogue. Ce qui est facultatif — les synthèses, les études
     * — ne paraît que renseigné.
     */
    public byte[] claimReport(UUID projectId) {
        return claimReport(projectId, Set.of());
    }

    /**
     * Le rapport d'action corrective client, sans les questions que l'on a
     * choisi d'en écarter.
     *
     * <p>Le choix ne fait que TAIRE ce que le lecteur de la fiche lit déjà : il
     * n'ouvre aucun accès. Un code inconnu du catalogue est ignoré ; une liste
     * plus longue que le catalogue ne peut pas en venir, elle est refusée.
     *
     * @param excludedQuestions les codes des questions à laisser hors du rapport
     */
    public byte[] claimReport(UUID projectId, Set<String> excludedQuestions) {
        if (excludedQuestions.size() > ResolutionSettings.MAX_QUESTIONS) {
            throw new ResolutionValidationException("exclude",
                    "At most " + ResolutionSettings.MAX_QUESTIONS + " excluded questions");
        }
        UUID tenant = context.requireTenantId();
        ResolutionPorts.ProjectHeader project = project(tenant, projectId);
        ResolutionSettings settings = settingsOf(tenant);
        ResolutionContent c = reconciled(tenant, project, sheets.findByProject(tenant, projectId)
                .map(ResolutionSheet::getContent)
                .orElseGet(ResolutionContent::empty));
        return renderer.render(new ClaimReport(c.clientName(), c.claimNumber(), project.title(),
                c.problemOwner() == null ? null : c.problemOwner().name(), c.openedOn(), c.closedOn(),
                severityLabel(settings, c.severity()), failureTypeLabel(settings, c.failureTypeCode()),
                steps(tenant, settings, c, excludedQuestions)));
    }

    /**
     * Les cinq étapes du rapport, et ce que chacune porte dans l'ordre.
     *
     * <p>L'ordre est celui de la FICHE à l'écran : un lecteur qui a rempli la
     * fiche retrouve le rapport dans la même suite, sans avoir à chercher où sa
     * réponse est passée.
     */
    private List<ClaimReport.Step> steps(UUID tenant, ResolutionSettings settings, ResolutionContent c,
                                         Set<String> exclues) {
        List<ClaimReport.Step> etapes = new ArrayList<>();
        List<ClaimReport.Block> definir = new ArrayList<>();
        addQuestions(definir, settings, c, SheetSection.DEFINE, exclues);
        etapes.add(new ClaimReport.Step("D : Définir — étape 1", definir));

        List<ClaimReport.Block> mesurer = new ArrayList<>();
        addQuestions(mesurer, settings, c, SheetSection.MEASURE, exclues);
        addProse(mesurer, "Synthèse des mesures", c.measureSummary());
        etapes.add(new ClaimReport.Step("M : Mesurer — étape 2", mesurer));

        List<ClaimReport.Block> analyser = new ArrayList<>();
        addQuestions(analyser, settings, c, SheetSection.CONTAIN, exclues);
        addProse(analyser, "Mesures conservatoires", c.containmentMeasures());
        analyser.add(new ClaimReport.Actions("Actions de confinement", containmentActions(c)));
        addQuestions(analyser, settings, c, SheetSection.ANALYZE, exclues);
        analyser.add(new ClaimReport.Figures("Diagramme d'Ishikawa", ishikawaFigures(tenant, c)));
        analyser.add(new ClaimReport.Figures("5 pourquoi", whyFigures(c)));
        addChecks(analyser, c);
        addProse(analyser, "Cause racine", c.rootCause());
        etapes.add(new ClaimReport.Step("A : Analyser — étape 3", analyser));

        List<ClaimReport.Block> ameliorer = new ArrayList<>();
        addQuestions(ameliorer, settings, c, SheetSection.IMPROVE, exclues);
        addProse(ameliorer, "Solutions retenues", c.retainedSolutions());
        ameliorer.add(new ClaimReport.Actions("Plan d'actions (dossiers CAPA)", actions(c)));
        etapes.add(new ClaimReport.Step("I : Améliorer — étape 4", ameliorer));

        List<ClaimReport.Block> controler = new ArrayList<>();
        addQuestions(controler, settings, c, SheetSection.CONTROL, exclues);
        addProse(controler, "Plan de surveillance", c.surveillancePlan());
        etapes.add(new ClaimReport.Step("C : Contrôler — étape 5", controler));
        return etapes;
    }

    /** Un texte libre ne paraît que RENSEIGNÉ : il est facultatif, et un cadre vide n'apprend rien. */
    private static void addProse(List<ClaimReport.Block> blocs, String label, String texte) {
        if (texte != null && !texte.isBlank()) {
            blocs.add(new ClaimReport.Prose(label, texte));
        }
    }

    /** Les études rattachées à l'analyse ne paraissent que COCHÉES. */
    private static void addChecks(List<ClaimReport.Block> blocs, ResolutionContent c) {
        List<String> etudes = new ArrayList<>();
        if (c.capabilityStudy()) {
            etudes.add("Étude Cp/Cpk et carte de contrôle");
        }
        if (c.gageRrStudy()) {
            etudes.add("Gage R&R");
        }
        if (!etudes.isEmpty()) {
            blocs.add(new ClaimReport.Checks("Études rattachées", etudes));
        }
    }

    /**
     * Les questions d'une étape, moins celles écartées.
     *
     * <p>Une étape dont on a écarté TOUTES les questions n'en porte plus le
     * bloc : vide, il s'imprimerait « Non renseigné », et affirmerait au client
     * une absence de réponse là où l'on a seulement choisi de ne pas la montrer.
     * Une étape que le catalogue laisse sans question garde, elle, son bloc.
     */
    private static void addQuestions(List<ClaimReport.Block> blocs, ResolutionSettings settings,
                                     ResolutionContent c, SheetSection section, Set<String> exclues) {
        ClaimReport.Questions retenues = questions(settings, c, section, exclues);
        boolean toutesEcartees = retenues.answers().isEmpty()
                && settings.questions().stream().anyMatch(q -> q.section() == section);
        if (!toutesEcartees) {
            blocs.add(retenues);
        }
    }

    /** Les questions d'une étape hors celles écartées, dans l'ordre du catalogue, avec leur réponse en clair. */
    static ClaimReport.Questions questions(ResolutionSettings settings, ResolutionContent c,
                                           SheetSection section, Set<String> exclues) {
        List<ClaimReport.Answer> out = new ArrayList<>();
        for (SheetQuestion q : settings.questions()) {
            if (q.section() == section && !exclues.contains(q.code())) {
                out.add(new ClaimReport.Answer(q.label(),
                        readableOrNull(q.answerType(), c.answers().get(q.code()))));
            }
        }
        return new ClaimReport.Questions(out);
    }

    /**
     * L'arête d'Ishikawa du diagramme lié : une branche par catégorie, les
     * causes dans l'ordre du diagramme.
     *
     * <p>Les causes sortaient en lignes de texte « catégorie : libellé ». Un
     * Ishikawa vaut par sa FORME — ce qu'on y lit, c'est quelle famille porte le
     * plus de causes — et une liste ne la montre pas.
     */
    private List<ClaimReport.Figure> ishikawaFigures(UUID tenant, ResolutionContent c) {
        if (c.ishikawaId() == null) {
            return List.of();
        }
        return ishikawas.tree(tenant, c.ishikawaId())
                .map(arbre -> List.of(new ClaimReport.Figure(ClaimReport.FigureKind.FISHBONE,
                        arbre.problemStatement(), fishboneNodes(arbre.causes()),
                        arbre.branches())))
                .orElseGet(List::of);
    }

    /**
     * Les causes d'un Ishikawa dans l'ordre et au rang où l'arête doit les tracer.
     *
     * <p>Deux choses se décident ici, et aucune ne peut se décider plus bas.
     *
     * <p>LE RANG. Le port livre les causes à plat, chacune avec sa parente. Toutes
     * partaient donc au rang 1, et une sous-cause se dessinait en sœur de la cause
     * dont elle découle : l'arête disait que « l'habilitation de l'intérimaire »
     * était une piste indépendante, alors qu'elle est la réponse à la cause du
     * dessus. Sur un rapport client, c'est une affirmation fausse sur l'analyse.
     *
     * <p>L'ORDRE. La source trie par catégorie puis par date de création : une
     * sous-cause créée après coup se retrouve loin de sa parente, parfois après
     * une autre cause de premier niveau. Un rang sans l'ordre ne servirait à rien
     * — on reprend donc chaque cause de premier niveau, puis SA descendance.
     *
     * <p>LA FAMILLE est celle de la cause de premier niveau, pour toute sa
     * descendance : une sous-cause porte sa propre catégorie en base, et la suivre
     * ferait sauter la sous-cause sur une autre branche que sa parente, où plus
     * rien ne la rattacherait.
     *
     * <p>Une cause dont la parente est absente de la liste est traitée comme une
     * cause de premier niveau, et une parenté qui bouclerait s'arrête au premier
     * nœud déjà vu : aucune cause ne disparaît du rapport, quelle que soit la
     * cohérence des données — un rapport client qui perd une cause en silence est
     * le pire des aboutissements.
     */
    static List<ClaimReport.Node> fishboneNodes(List<ResolutionPorts.CauseLine> causes) {
        Set<UUID> connues = new HashSet<>();
        for (ResolutionPorts.CauseLine cause : causes) {
            if (cause.id() != null) {
                connues.add(cause.id());
            }
        }
        Map<UUID, List<ResolutionPorts.CauseLine>> enfants = new LinkedHashMap<>();
        List<ResolutionPorts.CauseLine> racines = new ArrayList<>();
        for (ResolutionPorts.CauseLine cause : causes) {
            UUID parent = cause.parentId();
            if (parent == null || !connues.contains(parent)) {
                racines.add(cause);
            } else {
                enfants.computeIfAbsent(parent, k -> new ArrayList<>()).add(cause);
            }
        }
        List<ClaimReport.Node> sortie = new ArrayList<>();
        Set<UUID> vues = new HashSet<>();
        for (ResolutionPorts.CauseLine racine : racines) {
            descendre(racine, racine.category(), 1, enfants, vues, sortie);
        }
        // LE RAMASSAGE. Une parenté qui bouclerait ne laisserait AUCUNE racine,
        // et la boucle ci-dessus ne rendrait rien du tout : les causes
        // concernées disparaîtraient du rapport en silence. On reprend donc au
        // premier niveau tout ce que la descente n'a pas atteint. Rien ne
        // garantit cette cohérence côté base, et le rapport engage l'entreprise.
        //
        // La condition porte sur une identite CONNUE, et pas seulement sur
        // l'absence de la cause parmi les vues : une cause sans identite est
        // deja sortie — racine faute de parente reconnue, ou enfant d'une
        // parente qui l'est — et le ramassage la doublerait.
        for (ResolutionPorts.CauseLine cause : causes) {
            if (cause.id() != null && !vues.contains(cause.id())) {
                descendre(cause, cause.category(), 1, enfants, vues, sortie);
            }
        }
        return sortie;
    }

    private static void descendre(ResolutionPorts.CauseLine cause, String famille, int profondeur,
                                  Map<UUID, List<ResolutionPorts.CauseLine>> enfants, Set<UUID> vues,
                                  List<ClaimReport.Node> sortie) {
        if (cause.id() != null && !vues.add(cause.id())) {
            return;
        }
        sortie.add(new ClaimReport.Node(famille, cause.label(), profondeur));
        for (ResolutionPorts.CauseLine enfant : enfants.getOrDefault(cause.id(), List.of())) {
            descendre(enfant, famille, profondeur + 1, enfants, vues, sortie);
        }
    }

    /** Le constat qui ouvre une descente de 5 pourquoi. */
    static final String RAIL_FACT = "FACT";
    /** Un pourquoi de la descente ; son rang est son ordre. */
    static final String RAIL_WHY = "WHY";
    /** La cause racine qui conclut la descente. */
    static final String RAIL_ROOT = "ROOT";
    /** L'action qui découle de la descente. */
    static final String RAIL_ACTION = "ACTION";

    /**
     * Les descentes de 5 pourquoi, une par chaîne renseignée.
     *
     * <p>La descente PORTE le sens : chaque pourquoi répond au précédent, et
     * c'est l'enchaînement qu'un auditeur vient vérifier. Une chaîne qui conclut
     * à une cause racine ferme son dernier barreau sous ce titre-là ; une chaîne
     * qui s'arrête sans conclure ne se lit pas pareil.
     */
    static List<ClaimReport.Figure> whyFigures(ResolutionContent c) {
        List<ClaimReport.Figure> figures = new ArrayList<>();
        for (WhyChain w : c.whys()) {
            List<String> pourquoi = w.whys() == null ? List.<String>of()
                    : w.whys().stream().filter(x -> x != null && !x.isBlank()).toList();
            boolean sansConstat = w.cause() == null || w.cause().isBlank();
            if (pourquoi.isEmpty() && sansConstat) {
                continue;
            }
            List<ClaimReport.Node> noeuds = new ArrayList<>();
            if (!sansConstat) {
                noeuds.add(new ClaimReport.Node(RAIL_FACT, w.cause().strip(), 1));
            }
            // LE RANG COMPTE LES POURQUOI, et rien d'autre. Compter les barreaux
            // faisait commencer la descente a « Pourquoi 2 » des qu'un constat
            // l'ouvrait : le premier pourquoi n'est pas le deuxieme.
            for (int i = 0; i < pourquoi.size(); i++) {
                boolean dernier = i == pourquoi.size() - 1;
                noeuds.add(new ClaimReport.Node(dernier && w.rootCause() ? RAIL_ROOT : RAIL_WHY,
                        pourquoi.get(i).strip(), i + 1));
            }
            if (w.action() != null && !w.action().isBlank()) {
                noeuds.add(new ClaimReport.Node(RAIL_ACTION, w.action().strip(), pourquoi.size() + 1));
            }
            figures.add(new ClaimReport.Figure(ClaimReport.FigureKind.WHY_CHAIN,
                    BRANCHES.get(w.branch()), noeuds));
        }
        return figures;
    }

    private static String readableOrNull(AnswerType type, String value) {
        return value == null || value.isBlank() ? null : readable(type, value);
    }

    private static final Map<WhyBranch, String> BRANCHES = Map.of(
            WhyBranch.OCCURRENCE, "Pourquoi le problème est-il survenu ?",
            WhyBranch.DETECTION, "Pourquoi n'a-t-il pas été détecté ?",
            WhyBranch.SYSTEMIC, "Pourquoi le système l'a-t-il permis ?");

    private static final Map<ActionStatus, String> STATUSES = Map.of(
            ActionStatus.OPEN, "Ouverte",
            ActionStatus.IN_PROGRESS, "En cours",
            ActionStatus.IN_REVIEW, "En revue",
            ActionStatus.CLOSED, "Clôturée");

    /** Les actions de confinement, en tableau, comme le plan d'amélioration. */
    static List<ClaimReport.Action> containmentActions(ResolutionContent c) {
        return c.actions().stream().filter(ActionLine::containment).map(ResolutionService::reportAction).toList();
    }

    /** Le plan d'actions de la phase Améliorer, en tableau. */
    static List<ClaimReport.Action> actions(ResolutionContent c) {
        return c.actions().stream().filter(a -> !a.containment()).map(ResolutionService::reportAction).toList();
    }

    private static ClaimReport.Action reportAction(ActionLine a) {
        return new ClaimReport.Action(a.action(), NATURES.get(a.effectiveNature()),
                a.criticity() == null ? null : CRITICITIES.get(a.criticity()),
                a.responsible() == null ? null : a.responsible().name(), STATUSES.get(a.status()),
                a.plannedOn(), a.doneOn(), a.percent());
    }

    private static final Map<ActionNature, String> NATURES = Map.of(
            ActionNature.CONTAINMENT, "Endiguement",
            ActionNature.CORRECTIVE, "Corrective",
            ActionNature.PREVENTIVE, "Préventive");

    private static final Map<ActionCriticity, String> CRITICITIES = Map.of(
            ActionCriticity.LOW, "Faible",
            ActionCriticity.MEDIUM, "Moyenne",
            ActionCriticity.HIGH, "Élevée",
            ActionCriticity.CRITICAL, "Critique");

    /** Le code d'une liste fermée, en clair pour le client. */
    static String readable(AnswerType type, String value) {
        if (type == AnswerType.TEXT) {
            return value;
        }
        return switch (value) {
            case "YES" -> "Oui";
            case "NO" -> "Non";
            case "NA" -> "Sans objet";
            case "UNKNOWN" -> "Inconnu";
            default -> value;
        };
    }

    private static String severityLabel(ResolutionSettings settings, Integer level) {
        if (level == null) {
            return null;
        }
        return settings.severities().stream().filter(s -> s.level() == level)
                .map(s -> s.level() + " - " + s.label()).findFirst().orElse(String.valueOf(level));
    }

    private static String failureTypeLabel(ResolutionSettings settings, String code) {
        if (code == null) {
            return null;
        }
        return settings.failureTypes().stream().filter(f -> f.code().equals(code))
                .map(f -> f.code() + " - " + f.label()).findFirst().orElse(code);
    }

    // ---------- l'etat reel des lignes d'action ----------

    /**
     * La fiche telle qu'elle se LIT vraiment : ses lignes d'action alignees sur
     * leur dossier CAPA, et sa date de creation prise au projet quand elle n'a
     * pas ete saisie.
     *
     * <p>C'est une lecture, pas une ecriture : rien n'est reenregistre. La
     * fiche et le dossier ne divergent donc plus, quel que soit l'ecran par
     * lequel l'action a bouge.
     */
    private ResolutionContent reconciled(UUID tenant, ResolutionPorts.ProjectHeader project,
                                         ResolutionContent c) {
        List<ActionLine> lignes = aligned(tenant, c.actions());
        LocalDate ouverture = c.openedOn() == null ? project.createdOn() : c.openedOn();
        if (lignes == c.actions() && ouverture == c.openedOn()) {
            return c;
        }
        return new ResolutionContent(c.clientName(), c.claimNumber(), c.problemOwner(), c.team(),
                ouverture, c.closedOn(), c.severity(), c.failureTypeCode(), c.customerSymptoms(),
                c.answers(), c.measureSummary(), c.containmentMeasures(), c.rootCause(),
                c.retainedSolutions(), c.surveillancePlan(), c.whys(), lignes, c.ishikawaId(),
                c.measuresEnabled(), c.capabilityStudy(), c.gageRrStudy());
    }

    /** Les lignes, chacune alignee sur son dossier ; celles sans dossier gardent le leur. */
    private List<ActionLine> aligned(UUID tenant, List<ActionLine> lignes) {
        Set<UUID> dossiers = new LinkedHashSet<>();
        for (ActionLine a : lignes) {
            if (a.capaId() != null) {
                dossiers.add(a.capaId());
            }
        }
        if (dossiers.isEmpty()) {
            return lignes;
        }
        Map<UUID, ResolutionPorts.CapaState> etats = capas.states(tenant, dossiers);
        return lignes.stream().map(a -> align(a, a.capaId() == null ? null : etats.get(a.capaId()))).toList();
    }

    /**
     * Une ligne et son dossier, remis d'accord.
     *
     * <p>LE DOSSIER DECIDE (ADR 0117). La ligne portait son propre statut, que
     * seul un geste fait DEPUIS LA FICHE mettait a jour : une action close
     * depuis le module CAPA laissait la fiche -- et le rapport client -- sur
     * « Ouverte ».
     *
     * <p>L'ACHEVEMENT JOUE DANS LES DEUX SENS, et c'est ce qui compte ici.
     * Une action faite vaut 100 %, et sa date est celle que son dossier a
     * inscrite : les deux se constatent, elles ne se saisissent pas. Une action
     * qui n'est PAS faite ne peut ni valoir 100 % ni porter une date de
     * cloture -- une action rouverte gardait les deux, et le projet se
     * refermait tout seul sur une action redevenue a traiter.
     *
     * <p>La NATURE suit la meme regle : la ligne en garde la copie prise a
     * l'ouverture de la CAPA, et une action requalifiee ensuite dans le module
     * CAPA sortait au rapport sous son ancienne nature.
     *
     * <p>Les 100 % d'une action pas faite sont donc repris : ils avaient ete
     * poses PAR l'achevement, et l'achevement est defait. Un avancement saisi a
     * la main en dessous de 100 reste, lui : personne ne l'a contredit.
     */
    static ActionLine align(ActionLine a, ResolutionPorts.CapaState etat) {
        if (etat == null) {
            return a;
        }
        int pourcent;
        if (etat.done()) {
            pourcent = 100;
        } else {
            pourcent = a.percent() >= 100 ? 0 : a.percent();
        }
        LocalDate faitLe = null;
        if (etat.done()) {
            faitLe = etat.doneOn() != null ? etat.doneOn() : a.doneOn();
        }
        ActionNature nature = etat.nature() != null ? etat.nature() : a.nature();
        return new ActionLine(a.createdOn(), a.action(), a.responsible(), etat.status(), a.plannedOn(),
                faitLe, pourcent, a.notes(), a.capaId(), a.containment(), nature, a.criticity());
    }

    // ---------- outils ----------

    private ResolutionSettings settingsOf(UUID tenant) {
        return settingsStore.find(tenant).orElseGet(ResolutionSettings::platformDefaults);
    }

    private ResolutionPorts.ProjectHeader project(UUID tenant, UUID projectId) {
        return projects.find(tenant, projectId)
                .orElseThrow(() -> new ResolutionNotFoundException("DMAIC project not found: " + projectId));
    }

    private SheetPhoto photo(UUID tenant, UUID projectId, int slot) {
        return photos.find(tenant, projectId, slot)
                .orElseThrow(() -> new ResolutionNotFoundException("No photo in slot " + slot));
    }

    private ResolutionDto.SheetView view(ResolutionPorts.ProjectHeader project, ResolutionSheet sheet, boolean saved,
                                         ResolutionSettings settings, UUID tenant) {
        ResolutionContent c = reconciled(tenant, project, sheet.getContent());
        Map<String, String> posees = new HashMap<>();
        c.answers().forEach((code, value) -> {
            if (settings.question(code).isPresent()) {
                posees.put(code, value);
            }
        });
        ResolutionContent visible = new ResolutionContent(c.clientName(), c.claimNumber(), c.problemOwner(),
                c.team(), c.openedOn(), c.closedOn(), c.severity(), c.failureTypeCode(), c.customerSymptoms(),
                posees, c.measureSummary(), c.containmentMeasures(), c.rootCause(), c.retainedSolutions(),
                c.surveillancePlan(), c.whys(), c.actions(), c.ishikawaId(), c.measuresEnabled(),
                c.capabilityStudy(), c.gageRrStudy());
        // Stockage éteint : la fiche reste lisible, sans ses photos, plutôt que de
        // répondre 503 pour un complément.
        List<ResolutionDto.PhotoView> photoViews = storage.available()
                ? photos.list(tenant, project.id()).stream().map(this::photoView).toList()
                : List.of();
        return new ResolutionDto.SheetView(project.id(), project.title(), project.problemStatement(), saved,
                visible, view(settings), photoViews, sheet.getUpdatedAt());
    }

    private ResolutionDto.PhotoView photoView(SheetPhoto p) {
        return new ResolutionDto.PhotoView(p.slot(), p.contentType(), p.sizeBytes(), p.remark(),
                storage.presignGet(p.objectKey()).toString());
    }

    private static ResolutionDto.SettingsView view(ResolutionSettings s) {
        return new ResolutionDto.SettingsView(s.questions(), s.failureTypes(), s.severities(), s.defaults());
    }
}
