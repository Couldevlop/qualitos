package com.openlab.qualitos.quality.nonconformity;

import com.openlab.qualitos.quality.authz.application.AuthorizationService;
import com.openlab.qualitos.quality.authz.application.RecordScope;
import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.capa.CapaDto;
import com.openlab.qualitos.quality.capa.CapaService;
import com.openlab.qualitos.quality.capa.CapaSourceType;
import com.openlab.qualitos.quality.common.CurrentUser;
import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.dmaic.DmaicDto;
import com.openlab.qualitos.quality.dmaic.DmaicService;
import com.openlab.qualitos.quality.pdca.application.PdcaDto;
import com.openlab.qualitos.quality.pdca.application.PdcaService;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceService;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceValidationException;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.NcRecurrenceDeclaration;
import com.openlab.qualitos.quality.nonconformity.subcategory.NcSubcategoryCatalog;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Module Non-Conformités (§4.3) : saisie terrain, workflow de traitement et
 * escalade vers une CAPA. Multi-tenant strict (tenant issu du JWT, jamais du body).
 */
@Service
@Transactional
public class NcService {

    /** Borne de l'intitulé d'un cycle PDCA comme d'un projet DMAIC, en base. */
    private static final int TITRE_MAX = 255;
    /** Borne de l'énoncé repris : large, mais la colonne n'est pas sans fond. */
    private static final int ENONCE_MAX = 4000;

    private final NonConformityRepository repository;
    /** L'équipe en charge de chaque écart — la première discipline du 8D (D1). */
    private final NcTeamMemberRepository teamMembers;
    /**
     * Ouverture du dossier CAPA par le module CAPA lui-même (ADR 0088) : le
     * dossier naît avec son action, son journal et ses notifications, comme
     * depuis n'importe quel autre écran.
     */
    private final CapaService capaService;
    /**
     * Les deux méthodes par lesquelles un écart se traite (§3.6). Le cycle et le
     * projet naissent par leur propre module : ils y gagnent leur numérotation,
     * leurs étapes initiales et leur journal, comme depuis n'importe quel écran.
     */
    private final PdcaService pdcaService;
    private final DmaicService dmaicService;
    private final ApplicationEventPublisher events;
    /** Sans « voir toutes les NC », on ne voit que celles qu'on a déclarées (ADR 0081). */
    private final RecordScope scope;
    /** Le catalogue qui dit si une nature d'écart existe, et sous quelle catégorie. */
    private final NcSubcategoryCatalog subcategories;

    /**
     * Le droit, tel que le client l a regle (ADR 0078).
     *
     * <p>Ici et non au point d entree : la cloture s ouvre a la personne
     * DESIGNEE sur cet ecart, et l intercepteur decide avant d avoir lu quel
     * ecart est vise -- il ne peut donc pas connaitre cette designation.
     */
    private final AuthorizationService authz;

    /**
     * Le registre des révisions de l'analyse de risque, vu à travers son port :
     * cet écart a-t-il déjà fait réviser le PFMEA, ou le plan de surveillance ?
     */
    private final NcRiskRevisionsPort riskRevisions;

    /**
     * La récidive DÉCLARÉE à la saisie : les écarts antérieurs que celui qui
     * saisit a reconnus comme le même problème.
     *
     * <p>Le module est à part, en couches (§18.3) : ce service plat l'appelle,
     * il ne le contient pas.
     */
    private final NcRecurrenceService recurrences;

    public NcService(NonConformityRepository repository, NcTeamMemberRepository teamMembers,
                     CapaService capaService,
                     PdcaService pdcaService, DmaicService dmaicService,
                     ApplicationEventPublisher events, RecordScope scope,
                     NcSubcategoryCatalog subcategories, AuthorizationService authz,
                     NcRiskRevisionsPort riskRevisions, NcRecurrenceService recurrences) {
        this.repository = repository;
        this.teamMembers = teamMembers;
        this.capaService = capaService;
        this.pdcaService = pdcaService;
        this.dmaicService = dmaicService;
        this.events = events;
        this.scope = scope;
        this.subcategories = subcategories;
        this.authz = authz;
        this.riskRevisions = riskRevisions;
        this.recurrences = recurrences;
    }

    /**
     * Liste filtrée du tenant courant.
     *
     * <p>Une spécification, et non une cascade de branches : à trois filtres il
     * fallait déjà huit combinaisons écrites à la main, et l'ajout de l'origine
     * en aurait demandé seize. Chaque critère nul est simplement ignoré.
     */
    @Transactional(readOnly = true)
    public Page<NcDto.Response> findAll(List<NcStatus> status, NcSeverity severity, NcCategory category,
                                        String subcategoryCode, NcOrigin origin, UUID productId,
                                        String recherche, Pageable pageable) {
        UUID tenantId = requireTenantId();
        Optional<UUID> seulement = NcScope.restriction(scope);
        Specification<NonConformity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            // Le tenant vient du jeton et n'est jamais optionnel (§18.2 #2).
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            // Une LISTE de statuts, pas un seul : « ouvertes » en vaut quatre.
            // Vide vaut absent -- un `in` sur rien ne rendrait aucun ecart, et
            // une liste vide signifie « pas de filtre », jamais « aucun ».
            if (status != null && !status.isEmpty()) {
                predicates.add(root.get("status").in(status));
            }
            if (severity != null) predicates.add(cb.equal(root.get("severity"), severity));
            if (category != null) predicates.add(cb.equal(root.get("category"), category));
            if (subcategoryCode != null && !subcategoryCode.isBlank()) {
                predicates.add(cb.equal(root.get("subcategoryCode"), subcategoryCode.strip()));
            }
            if (origin != null)   predicates.add(cb.equal(root.get("origin"), origin));
            // Filtré en base avec le tenant, jamais après coup en Java : trier une
            // page déjà découpée donnerait des pages incomplètes.
            if (productId != null) predicates.add(cb.equal(root.get("productId"), productId));
            seulement.ifPresent(moi -> predicates.add(cb.equal(root.get("reporterId"), moi)));
            // La recherche porte sur la référence ET sur l'intitulé : on cherche un
            // écart soit par le numéro qu'on a sous les yeux, soit par ce dont il
            // parle. En base, et non sur la page reçue : filtrer après coup ne
            // trouvait que ce qui était déjà affiché.
            if (recherche != null && !recherche.isBlank()) {
                String motif = "%" + echapperJoker(recherche.strip().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("reference")), motif, '\\'),
                        cb.like(cb.lower(root.get("title")), motif, '\\')));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<NonConformity> page = repository.findAll(spec, pageable);
        // Une requête pour toute la page : une par ligne ferait dix allers-retours
        // pour afficher dix écarts.
        Map<UUID, List<NcDto.TeamMemberRef>> equipes = equipesDe(tenantId,
                page.getContent().stream().map(NonConformity::getId).toList());
        return page.map(nc -> toResponse(nc, equipes.getOrDefault(nc.getId(), List.of())));
    }

    /**
     * Un « % » ou un « _ » tapé par l'utilisateur se cherche tel quel.
     *
     * <p>Sans cela ils jouent le joker de {@code like} : un « % » seul rendrait
     * TOUS les écarts sous couvert d'une recherche, et une suite de jokers ferait
     * travailler la base bien au-delà de ce que le texte laisse croire. Même
     * convention que la GED ({@code DocumentSpecifications.escapeLike}).
     */
    private static String echapperJoker(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    @Transactional(readOnly = true)
    public NcDto.Response findById(UUID id) {
        return toResponse(load(id));
    }

    /** Nombre de tentatives sur collision de référence concurrente (BUG #4). */
    private static final int REFERENCE_RETRY_ATTEMPTS = 3;

    /**
     * Les quatre états dans lesquels un écart est REFERMÉ, et donc les seuls
     * depuis lesquels il se rouvre.
     *
     * <p>Énumérés une fois : la liste a déjà été recopiée dans l'écran et dans le
     * service, et deux copies d'une même règle finissent par ne plus dire la même
     * chose.
     */
    private static final Set<NcStatus> EST_REFERME = Set.of(
            NcStatus.RESOLVED, NcStatus.CLOSED, NcStatus.CANCELLED, NcStatus.REJECTED);

    public NcDto.Response create(NcDto.CreateRequest request) {
        UUID tenantId = requireTenantId();
        // H2 (OWASP A01) : le rapporteur est dérivé du JWT (sub), jamais d'un champ de
        // body falsifiable. On retombe sur le body uniquement hors contexte authentifié
        // (tests unitaires de service) ; en production le principal est toujours présent.
        UUID reporterId = CurrentUser.userId().orElse(request.reporterId());

        NonConformity nc = new NonConformity();
        nc.setTenantId(tenantId);
        nc.setTitle(request.title());
        nc.setDescription(request.description());
        nc.setCategory(request.category());
        // Vérifié ici, pas dans l'écran : l'API est publique et la file
        // hors-ligne du mobile rejoue par le même chemin.
        nc.setSubcategoryCode(subcategories.resolve(request.subcategoryCode(), request.category()));
        nc.setSeverity(request.severity());
        nc.setStatus(NcStatus.OPEN);
        nc.setOrigin(NcOrigin.orDefault(request.origin()));
        nc.setDetectedAt(request.detectedAt());
        nc.setZone(request.zone());
        nc.setGeoLat(request.geoLat());
        nc.setGeoLng(request.geoLng());
        nc.setPhotoUrls(request.photoUrls());
        nc.setReporterId(reporterId);
        // Le NOM suit la même règle que l'identifiant : il vient du jeton. Il est
        // recopié une fois pour toutes parce qu'un signalement doit rester
        // attribuable même quand le compte disparaît de l'annuaire.
        nc.setReporterName(CurrentUser.displayName().orElse(null));
        nc.setProductId(request.productId());
        nc.setCustomerName(vide(request.customerName()));
        if (request.validatorId() != null) {
            exigerLeDroitDeDesigner(null);
        }
        nc.setValidatorId(request.validatorId());
        nc.setValidatorName(vide(request.validatorName()));
        nc.setBatchNumber(vide(request.batchNumber()));
        nc.setFmeaItemId(request.fmeaItemId());
        nc.setManufacturedOn(request.manufacturedOn());

        // L'INVARIANT EST LU AVANT D'ÉCRIRE QUOI QUE CE SOIT. Une récidive
        // reconnue sans date de fabrication ne mesure rien : la déclaration est
        // construite ici, où elle refuse, plutôt qu'après l'enregistrement, où
        // l'écart serait créé puis le lien rejeté -- et la récidive perdue sans
        // que personne ne le sache.
        // Le refus sort en 400, et non en 500 : le module de recidive parle sa
        // propre langue d'erreurs, servie par son propre gestionnaire sur SES
        // points d'entree. Ici, le refus remonte par POST /api/v1/nc, ou ce
        // gestionnaire ne s'applique pas -- sans traduction, « une recidive
        // reconnue exige la date de fabrication » serait arrive au navigateur
        // en panne serveur, et personne n'aurait su quoi corriger.
        NcRecurrenceDeclaration recidive;
        try {
            recidive = new NcRecurrenceDeclaration(
                    request.recurrenceOfNcIds(), request.manufacturedOn());
        } catch (IllegalArgumentException refus) {
            throw new NcValidationException(refus.getMessage());
        }

        // BUG #4 — Race sur la génération de référence : deux créations concurrentes
        // peuvent calculer la même référence et violer la contrainte d'unicité
        // (tenant_id, reference). On retente quelques fois en régénérant la référence ;
        // au-delà on laisse remonter → 409 via le GlobalExceptionHandler.
        DataIntegrityViolationException last = null;
        for (int attempt = 0; attempt < REFERENCE_RETRY_ATTEMPTS; attempt++) {
            nc.setReference(generateReference(tenantId, nc.getOrigin()));
            try {
                NonConformity saved = repository.saveAndFlush(nc);
                // L'équipe après l'écart : la ligne fille a besoin de son identifiant.
                remplacerEquipe(tenantId, saved.getId(), request.teamMembers());
                // Les liens de récidive de même : ils partent de l'écart créé.
                // Un écart antérieur introuvable annule la création entière : la
                // transaction est portée par le contrôleur, et créer l'écart en
                // perdant sa récidive serait pire que ne rien créer -- la mesure
                // d'efficacité compterait une CAPA comme tenue.
                try {
                    recurrences.declare(saved.getId(), recidive);
                } catch (NcRecurrenceValidationException refus) {
                    throw new NcValidationException(refus.getMessage());
                }
                announceCreation(saved);
                return toResponse(saved);
            } catch (DataIntegrityViolationException ex) {
                last = ex;
                // Référence reprise entre temps : on régénère et on retente.
            }
        }
        throw last;
    }

    /**
     * Annonce la création aux abonnés. L'événement porte le tenant de l'ENTITÉ :
     * son consommateur s'exécute après le commit, hors du contexte d'exécution
     * qui l'a produit.
     */
    private void announceCreation(NonConformity saved) {
        events.publishEvent(new NcCreatedEvent(
                saved.getTenantId(), saved.getId(), saved.getProductId(), saved.getFmeaItemId(),
                saved.getTitle(), saved.getDescription(), saved.getDetectedAt()));
    }

    public NcDto.Response update(UUID id, NcDto.UpdateRequest request) {
        NonConformity nc = load(id);
        // REJECTED est terminal comme les deux autres : rouvrir la saisie d'un
        // constat écarté laisserait réécrire ce que le client a lu.
        if (nc.getStatus() == NcStatus.CLOSED
                || nc.getStatus() == NcStatus.CANCELLED
                || nc.getStatus() == NcStatus.REJECTED) {
            throw new NcStateException("Cannot modify a " + nc.getStatus() + " non-conformity");
        }
        if (request.origin() != null) nc.setOrigin(request.origin());
        if (request.productId() != null) nc.setProductId(request.productId());
        if (request.fmeaItemId() != null) nc.setFmeaItemId(request.fmeaItemId());
        if (request.title() != null) nc.setTitle(request.title());
        if (request.description() != null) nc.setDescription(request.description());
        if (request.category() != null) nc.setCategory(request.category());
        // La nature se revérifie contre la catégorie EFFECTIVE après coup : changer
        // la catégorie sans changer la nature laisserait un classement incohérent.
        if (request.subcategoryCode() != null) {
            nc.setSubcategoryCode(request.subcategoryCode().isBlank()
                    ? null
                    : subcategories.resolve(request.subcategoryCode(), nc.getCategory()));
        } else if (request.category() != null && nc.getSubcategoryCode() != null) {
            nc.setSubcategoryCode(subcategories.resolve(nc.getSubcategoryCode(), nc.getCategory()));
        }
        if (request.severity() != null) nc.setSeverity(request.severity());
        // La date du constat se corrige, elle ne s'efface pas : l'entité en
        // exige une, et un écart sans date de détection ne se range dans aucun
        // mois.
        if (request.detectedAt() != null) nc.setDetectedAt(request.detectedAt());
        if (request.zone() != null) nc.setZone(request.zone());
        if (request.geoLat() != null) nc.setGeoLat(request.geoLat());
        if (request.geoLng() != null) nc.setGeoLng(request.geoLng());
        if (request.photoUrls() != null) nc.setPhotoUrls(request.photoUrls());
        // Vide EFFACE, absent n'y touche pas : une réclamation saisie au mauvais
        // client, ou rattachée au mauvais lot, doit pouvoir perdre la valeur
        // qu'on lui avait mise -- pas seulement la remplacer par une autre
        // fausse.
        // Le valideur désigné : fourni, il est réécrit en entier (identifiant et
        // nom ensemble) ; absent, il reste ce qu'il était. Un nom VIDE le
        // retire, comme partout ailleurs dans cette requête partielle — sans
        // quoi une désignation posée par erreur ne pourrait plus être défaite.
        boolean designationTouchee = request.validatorName() != null || request.validatorId() != null;
        if (designationTouchee && !Objects.equals(request.validatorId(), nc.getValidatorId())) {
            exigerLeDroitDeDesigner(nc);
        }
        if (request.validatorName() != null) {
            nc.setValidatorId(request.validatorId());
            nc.setValidatorName(vide(request.validatorName()));
        } else if (request.validatorId() != null) {
            nc.setValidatorId(request.validatorId());
        }
        if (request.customerName() != null) nc.setCustomerName(vide(request.customerName()));
        // Le commentaire du D4 : vide EFFACE, comme le reste de cette requête
        // partielle. Une note d'analyse écrite par erreur doit pouvoir être
        // retirée, et non seulement remplacée par un espace.
        if (request.causeAnalysisComment() != null) {
            nc.setCauseAnalysisComment(vide(request.causeAnalysisComment()));
        }
        if (request.batchNumber() != null) nc.setBatchNumber(vide(request.batchNumber()));
        // ABSENTE = INCHANGEE, comme le produit et la date du constat. Une date
        // n'a pas de forme vide a laquelle se ramener : son effacement se
        // DEMANDE, par un drapeau, et ce drapeau l'emporte sur la date fournie
        // -- « retire-la » est la derniere volonte exprimee.
        if (Boolean.TRUE.equals(request.clearManufacturedOn())) {
            nc.setManufacturedOn(null);
        } else if (request.manufacturedOn() != null) {
            nc.setManufacturedOn(request.manufacturedOn());
        }
        // L'équipe se corrige : quelqu'un part, quelqu'un arrive. Absente de la
        // requête, elle reste telle quelle — la mise à jour est partielle.
        if (request.teamMembers() != null) {
            remplacerEquipe(nc.getTenantId(), nc.getId(), request.teamMembers());
        }
        return toResponse(repository.save(nc));
    }

    // --- workflow ---

    /**
     * Ouvre l'analyse d'un écart (D4).
     *
     * <p><b>Un dossier déjà ouvert fait franchir les deux pas à la fois.</b> Le
     * confinement du D3 s'écrit AVANT la recherche de cause -- c'est l'ordre de
     * la méthode, et l'écran le permet : on ouvre le dossier CAPA sur un écart
     * à peine déclaré pour protéger le client tout de suite. L'écart restait
     * alors {@code OPEN}, puis passait {@code UNDER_ANALYSIS} — et n'en
     * sortait plus jamais : {@link #escalateToCapa} est le seul chemin vers
     * {@link NcStatus#ACTION_DEFINED}, et il refuse un second dossier. Le
     * bouton « Résoudre » restait éteint à vie, sans un mot, puisque les
     * motifs ne s'instruisent qu'à partir de cette étape.
     *
     * <p>L'invariant ne bouge pas, il s'applique dans l'autre sens : « ouvrir
     * la CAPA, c'est définir l'action ». Si l'action était déjà écrite quand
     * l'analyse s'ouvre, les deux faits sont vrais au même instant, et l'écart
     * est à {@code ACTION_DEFINED}. Sans dossier, rien ne change : l'analyse
     * s'ouvre seule, comme avant.
     */
    public NcDto.Response startAnalysis(UUID id, NcDto.StartAnalysisRequest request) {
        NonConformity nc = load(id);
        if (nc.getStatus() != NcStatus.OPEN) {
            throw new NcStateException("Only OPEN non-conformities can move to analysis");
        }
        nc.setStatus(nc.getCapaCaseId() == null
                ? NcStatus.UNDER_ANALYSIS
                : NcStatus.ACTION_DEFINED);
        if (request != null && request.rootCause() != null) {
            nc.setRootCause(request.rootCause());
        }
        return toResponse(repository.save(nc));
    }

    public NcDto.Response defineAction(UUID id) {
        NonConformity nc = load(id);
        if (nc.getStatus() != NcStatus.UNDER_ANALYSIS) {
            throw new NcStateException("Action can only be defined from UNDER_ANALYSIS");
        }
        nc.setStatus(NcStatus.ACTION_DEFINED);
        return toResponse(repository.save(nc));
    }

    public NcDto.Response resolve(UUID id, NcDto.ResolveRequest request) {
        NonConformity nc = load(id);
        if (nc.getStatus() != NcStatus.ACTION_DEFINED) {
            throw new NcStateException("Only ACTION_DEFINED non-conformities can be resolved");
        }
        // Résoudre, c'est dire « ce qui devait être fait l'a été ». Un dossier
        // encore OPEN ou IN_PROGRESS dit l'inverse sur la même page : l'écart
        // passait « résolu » au-dessus d'actions non exécutées, et les deux
        // fiches se contredisaient. Un dossier RESOLVED ne bloque pas — ses
        // actions sont faites, il reste à juger de leur efficacité, et c'est la
        // CLÔTURE de l'écart qui attend ce jugement.
        // Un écart sans aucune action décidée n'est pas « résolu » : il est
        // abandonné. Le registre le déclarait traité sans qu'une seule action
        // soit inscrite nulle part — ni sur la fiche, ni dans le rapport remis
        // au client, ni dans les indicateurs (ISO 9001 §10.2).
        // LE REFUS SE LIT (ADR 0148). Ces motifs-ci sont rédigés pour un
        // responsable qualité : ils nomment le geste qui manque. Levés en
        // `NcStateException`, ils ne sortaient que par le `detail`, que l'écran
        // n'affiche jamais — il rendait donc un 409 nu par « État incompatible,
        // rechargez la page », un conseil faux : recharger ne mène aucune
        // action à son terme. Seul le refus de machine à états, en tête de
        // méthode, reste écrit pour le développeur.
        if (sansDossier(nc)) {
            throw new NcGateException(
                    "Aucune action n'a été décidée sur cet écart.",
                    List.of("Aucune action n'est inscrite sur cet écart : "
                            + "ajoutez-en une au moins avant de le résoudre."));
        }
        List<String> aFaire = capaService.unexecutedCasesFor(
                nc.getCapaCaseId(), nc.getReference());
        if (!aFaire.isEmpty()) {
            // LE REFUS COMPTE LES ACTIONS, et non les dossiers. « 2 dossiers CAPA
            // ont des actions à mener » disait où chercher sans dire combien de
            // gestes restaient : il fallait ouvrir chaque dossier pour le savoir,
            // alors que le serveur tient le compte. Le décompte porte sur TOUS
            // les dossiers, hors portée compris (ADR 0081) — la résolution ne
            // peut pas dépendre de qui la demande — et c'est pourquoi il ne nomme
            // rien.
            int ouvertes = capaService.unexecutedActionCountFor(
                    nc.getCapaCaseId(), nc.getReference());
            // ZÉRO ACTION et pourtant un dossier qui résiste : le dossier n'en
            // porte aucune. Le cas vient des dossiers ouverts avant que
            // l'ouverture n'en crée une d'office ; le compter « 0 actions
            // ouvertes » dirait le contraire de ce qui bloque.
            if (ouvertes > 0) {
                throw new NcGateException(
                        ouvertes + " action(s) restent à mener.",
                        List.of(ouvertes == 1
                                ? "1 action reste à mener : terminez-la avant de résoudre l'écart."
                                : ouvertes + " actions restent à mener : "
                                  + "terminez-les avant de résoudre l'écart."));
            }
            // ZÉRO ACTION ET POURTANT UN DOSSIER QUI RÉSISTE : il n'en porte
            // aucune. Le dossier dont les actions étaient faites mais jugées
            // inefficaces passait aussi par ici, et le motif lui demandait de
            // terminer un geste déjà terminé ; depuis que l'inefficacité rend
            // l'action au traitement avec son dossier, ce cas-là se compte
            // au-dessus, et se dit juste.
            // Les noms ne sortent que SOUS PORTÉE (ADR 0081) : le décompte, lui,
            // porte sur tous les dossiers, car la résolution ne peut pas
            // dépendre de qui la demande. La phrase se passe donc des noms
            // quand le lecteur n'y a pas droit.
            List<String> vus = capaService.unexecutedCaseNamesInScopeFor(
                    nc.getCapaCaseId(), nc.getReference());
            String lesquels = vus.isEmpty() ? "" : " (" + String.join(", ", vus) + ")";
            throw new NcGateException(
                    aFaire.size() + " dossier(s) sans action à mener.",
                    List.of(aFaire.size() == 1
                            ? "Un dossier de traitement" + lesquels + " ne porte aucune action à "
                              + "mener : ajoutez-y l'action attendue, ou écartez le dossier."
                            : aFaire.size() + " dossiers de traitement" + lesquels + " ne portent "
                              + "aucune action à mener : ajoutez-y les actions attendues, ou "
                              + "écartez ces dossiers."));
        }
        nc.setStatus(NcStatus.RESOLVED);
        // Facultative : une note vide ne s'ecrit pas, pour ne pas remplacer par
        // une chaine blanche ce qu'une reprise anterieure aurait laisse.
        String note = request.resolutionNote();
        if (note != null && !note.isBlank()) {
            nc.setResolutionNote(note.trim());
        }
        nc.setResolvedAt(Instant.now());
        // QUI résout : sans cette trace, la règle du second regard n'a pas de
        // prise, et la clôture ne pourrait pas distinguer l'auteur de la
        // résolution de celui qui la valide.
        nc.setResolvedById(CurrentUser.userId().orElse(null));
        nc.setResolvedByName(CurrentUser.displayName().orElse(null));
        NonConformity enregistre = repository.save(nc);
        // L'ÉCART CESSE ICI DE RETENIR SES DOSSIERS (ADR 0147). L'ordre réel
        // est presque toujours : terminer les actions, PUIS résoudre l'écart.
        // À la première étape les dossiers ne pouvaient pas se fermer — l'écart
        // était encore ouvert — et rien ensuite ne revenait essayer : ils
        // seraient restés « résolus » indéfiniment, et l'écart, qui attend que
        // ses dossiers soient clos, n'aurait jamais pu se clore non plus.
        capaService.fermerLesDossiersDe(enregistre.getCapaCaseId(), enregistre.getReference());
        return toResponse(enregistre);
    }

    /**
     * Clôt l'écart — à condition que ce qui le traite soit terminé.
     *
     * <p>Un écart clos dit « plus rien à faire ici ». Le clore pendant que son
     * dossier CAPA est encore ouvert mentait sur deux tableaux : l'écart
     * disparaissait des listes de travail alors que son action restait à mener,
     * et le dossier continuait à vivre sans que personne ne vienne plus le
     * relire. Les indicateurs comptaient un écart traité et une action en
     * retard, pour un seul et même sujet.
     *
     * <p>Un dossier {@code REJECTED} ne bloque pas : il a été instruit puis
     * écarté, c'est une fin. Un dossier disparu du client ne bloque pas non
     * plus — on ne retient pas un écart pour un dossier qui n'existe plus.
     */
    /**
     * LE REFUS NE DOIT PAS EFFACER LA RÉPONSE QUI LE PROVOQUE.
     *
     * <p>{@code NcGateException} est une {@code RuntimeException} : sans cette
     * exception au rollback, le {@code save} qui précède le verrou était annulé
     * avec la transaction. La réponse d'impact n'était donc jamais écrite quand
     * elle retenait — le commentaire qui l'affirmait depuis l'ADR 0148 décrivait
     * une intention, pas le comportement.
     *
     * <p>Sans cela, la mise à jour déclarée « non » ne serait jamais relue :
     * le bandeau de la fiche n'afficherait aucun des deux motifs, et la fenêtre
     * redemanderait une réponse déjà donnée. Le verrou tiendrait — il se calcule
     * dans l'appel — mais plus rien n'expliquerait pourquoi.
     */
    @Transactional(noRollbackFor = NcGateException.class)
    public NcDto.Response close(UUID id, NcDto.CloseRequest request) {
        NonConformity nc = load(id);
        exigerLeDroitDeClore(nc);
        if (nc.getStatus() != NcStatus.RESOLVED) {
            throw new NcStateException("Only RESOLVED non-conformities can be closed");
        }
        // TOUS les dossiers CAPA de l'écart, et pas seulement celui de
        // l'escalade. La règle ne regardait que `capaCaseId` : un dossier ouvert
        // depuis le registre des CAPA en citant la référence de l'écart restait
        // invisible, et on refermait le constat au-dessus d'un traitement encore
        // en cours — le registre déclarait le problème réglé pendant que le
        // dossier, lui, disait le contraire (ISO 9001 §10.2).
        //
        // Le refus NOMME les dossiers en travail : « il reste des CAPA » envoie
        // chercher, « il reste : Remplacer le roulement » dit quoi faire.
        List<String> enTravail = capaService.unsettledCasesFor(
                nc.getCapaCaseId(), nc.getReference());
        if (!enTravail.isEmpty()) {
            throw new NcStateException(
                    "Non-conformity cannot be closed while " + enTravail.size()
                    + " CAPA case(s) remain open"
                    + nommes(capaService.unsettledCaseNamesInScopeFor(
                            nc.getCapaCaseId(), nc.getReference())));
        }
        // CE QUE L'ÉCART ENSEIGNE À L'ANALYSE DE RISQUE, tranché ici.
        //
        // APRÉS les obstacles qui préexistent, et non avant : un dossier CAPA
        // encore en travail retient la clôture pour une autre raison, et
        // inscrire sur la fiche une décision que ce refus-là vient d'annuler
        // la daterait d'un geste qui n'a pas eu lieu.
        //
        // La réponse est en revanche enregistrée avant d'étre opposée à son
        // propre verrou : un second essai n'a pas à la redonner, et « non » est
        // une décision comme « oui » -- datée, imputable, et c'est elle que
        // l'auditeur vient lire quand le PFMEA n'a pas bougé.
        exigeLaReponseSurLaMiseAJour(request);
        nc.setPfmeaImpacted(request.pfmeaImpacted());
        nc.setControlPlanImpacted(request.controlPlanImpacted());
        // LA RÉPONSE N'EST GARDÉE QUE SI LA QUESTION EST POSÉE : revenir à un
        // impact « non » efface la mise à jour répondue lors d'un essai
        // précédent, sans quoi la fiche garderait un « oui » sur une question
        // que l'écart ne pose plus -- et le rapport 8D le lirait.
        nc.setPfmeaUpdated(Boolean.TRUE.equals(request.pfmeaImpacted())
                ? request.pfmeaUpdated() : null);
        nc.setControlPlanUpdated(Boolean.TRUE.equals(request.controlPlanImpacted())
                ? request.controlPlanUpdated() : null);
        List<String> risque = retientLaCloture(nc);
        if (!risque.isEmpty()) {
            repository.save(nc);
            // Un refus LISIBLE, et qui nomme le document : « il manque une
            // révision » envoie chercher, « le PFMEA attend la sienne » dit quoi
            // faire. Un 409 nu se traduisait à l'écran par « rechargez la page »,
            // un conseil faux -- recharger ne révise rien.
            throw new NcGateException(
                    "La clôture attend la révision de " + risque.size()
                    + " document(s) d'analyse de risque.", risque);
        }
        nc.setStatus(NcStatus.CLOSED);
        nc.setClosedAt(Instant.now());
        // La trace du second regard lui-même : c'est elle qu'un auditeur vient
        // lire, et sans elle la règle serait appliquée sans être démontrable.
        nc.setClosedById(CurrentUser.userId().orElse(null));
        nc.setClosedByName(CurrentUser.displayName().orElse(null));
        return toResponse(repository.save(nc));
    }

    /**
     * DÉSIGNER UN VALIDEUR EST UN ACTE DE GOUVERNANCE, pas une donnée de fiche.
     *
     * <p>La désignation <b>accorde</b> le droit de clore cet écart à quelqu'un
     * qui ne l'a pas. Laissée libre, elle se retournait contre la règle qu'elle
     * sert, de deux façons :
     *
     * <ol>
     *   <li><b>On ne donne pas un pouvoir qu'on n'a pas.</b> Déclarer un écart
     *       est ouvert à tout utilisateur ({@code nc.create} comprend
     *       {@code USER} et {@code AUDITOR}) : sans cette garde, n'importe qui
     *       se désignait valideur de l'écart qu'il déclare, et gagnait sur lui
     *       un droit que le catalogue réserve au pilotage. Désigner exige donc
     *       {@code nc.close} — le droit même qu'on transmet.</li>
     *   <li><b>On ne choisit pas celui qui nous relit.</b> Après la résolution,
     *       la personne qui l'a écrite ne peut plus toucher à la désignation :
     *       elle y nommerait un complaisant, et le second regard deviendrait un
     *       tampon qu'elle aurait choisi elle-même. Les autres détenteurs du
     *       droit, eux, peuvent encore désigner — c'est précisément ce qui
     *       débloque un écart résolu dont le valideur a quitté
     *       l'organisation.</li>
     * </ol>
     *
     * <p>Se désigner soi-même n'est PAS refusé : qui a {@code nc.close} détient
     * déjà ce droit sur tous les écarts, et la désignation ne lui ajoute rien.
     * Le refuser interdirait un geste sans effet.
     *
     * @param nc l'écart visé, ou {@code null} à la déclaration — il n'a pas
     *           encore d'histoire, seule la première règle s'applique.
     */
    private void exigerLeDroitDeDesigner(NonConformity nc) {
        if (!authz.has(Permission.NC_CLOSE)) {
            throw new AccessDeniedException("Access denied");
        }
    }

    /**
     * LE SECOND REGARD : qui peut clore cet écart, et qui ne peut pas.
     *
     * <p>Deux questions, et deux refus différents.
     *
     * <p><b>Le droit d'abord.</b> Clore appartient aux rôles de pilotage, et à
     * la personne <b>désignée</b> sur cet écart — même si elle n'a aucun rôle
     * qualité. Sans cette seconde voie, une organisation qui ne compte qu'un
     * responsable qualité ne pourrait plus rien clore dès lors qu'on exige deux
     * personnes : c'est lui qui résout, et lui seul qui a le droit de clore. La
     * désignation ouvre donc la porte à un regard venu d'ailleurs — un chef
     * d'atelier, un pilote de processus, un confrère d'un autre service. Le
     * refus est un 403 muet : on n'explique pas le modèle de droits à qui n'en
     * a pas.
     *
     * <p><b>UN SECOND REGARD N'EST PLUS EXIGÉ</b> (ADR 0147). La personne qui a
     * écrit la résolution peut clore l'écart elle-même. La règle d'avant
     * — personne ne valide son propre travail — arrêtait les organisations où
     * la même personne constate, traite et clôt, et laissait des écarts
     * entièrement résolus bloqués faute d'un second utilisateur disponible.
     *
     * <p>Ce qui disparaît est le BLOCAGE, pas la TRACE : {@code resolvedById} et
     * {@code closedById} restent écrits et datés. Un auditeur qui veut savoir si
     * les deux gestes sont d'une même main lit les deux champs, et c'est à
     * l'organisation de décider si cela lui convient — ce que le logiciel ne
     * décide plus à sa place.
     *
     * <p>Vérifié ICI et non au point d'entrée : la désignation est portée par
     * l'écart, et l'intercepteur de permissions tranche avant de savoir lequel
     * est visé.
     */
    private void exigerLeDroitDeClore(NonConformity nc) {
        UUID moi = CurrentUser.userId().orElse(null);
        boolean designe = nc.getValidatorId() != null && nc.getValidatorId().equals(moi);
        if (!designe && !authz.has(Permission.NC_CLOSE)) {
            throw new AccessDeniedException("Access denied");
        }
    }

    /**
     * RENVOIE LE TRAITEMENT AU PILOTE, sous le second regard.
     *
     * <p>Le second regard n'avait qu'une réponse : clore. Si l'action corrective
     * ne répondait pas à la cause, si une preuve manquait, si le rapport se
     * trompait, la personne qui valide n'avait aucun geste pour le dire — on
     * téléphonait au pilote, et le registre gardait un écart « résolu » que
     * personne ne clôturait, sans qu'aucune fiche ne porte la raison de cette
     * attente.
     *
     * <p>MÊME PORTE QUE LA CLÔTURE : {@link #exigerLeDroitDeClore} d'abord, et
     * le même refus. Clore et renvoyer sont les deux réponses d'un seul acte —
     * qui peut dire oui doit pouvoir dire non.
     *
     * <p>RETOUR À {@link NcStatus#ACTION_DEFINED}, et non à {@code OPEN} : le
     * renvoi dit que le traitement n'est pas encore bon, pas que l'instruction
     * est à refaire. C'est aussi le seul état depuis lequel {@link #resolve} se
     * reprend, donc celui qui rend l'écart à son pilote sans lui faire
     * retraverser l'analyse. La reprise ({@link #reopen}), elle, reste ce
     * qu'elle est : un écart REFERMÉ qui revient, et elle repart du début.
     *
     * <p>RIEN n'est effacé — ni {@code resolvedAt}, ni la note de résolution, ni
     * qui a résolu. Ce sont des faits datés ; le renvoi en est un de plus, et
     * c'est le plus récent qui dit où en est l'écart.
     *
     * @throws NcStateException si l'écart n'est pas résolu, ou si celui qui
     *                          renvoie est celui qui a résolu
     */
    public NcDto.Response sendBack(UUID id, NcDto.SendBackRequest request) {
        NonConformity nc = load(id);
        exigerLeDroitDeClore(nc);
        if (nc.getStatus() != NcStatus.RESOLVED) {
            throw new NcStateException(
                    "Only a RESOLVED non-conformity can be sent back for modification:"
                    + " this one is " + nc.getStatus());
        }
        nc.setStatus(NcStatus.ACTION_DEFINED);
        nc.setSentBackAt(Instant.now());
        // Message facultatif : le FAIT du renvoi est ce qui compte, son
        // explication est un plus. Une chaîne blanche ne s'écrit pas, pour ne
        // pas remplacer par du vide le motif d'un renvoi antérieur.
        nc.setSentBackReason(vide(request == null ? null : request.message()));
        nc.setSentBackById(CurrentUser.userId().orElse(null));
        nc.setSentBackByName(CurrentUser.displayName().orElse(null));
        return toResponse(repository.save(nc));
    }

    public NcDto.Response cancel(UUID id) {
        NonConformity nc = load(id);
        if (nc.getStatus() != NcStatus.OPEN && nc.getStatus() != NcStatus.UNDER_ANALYSIS) {
            throw new NcStateException("Only OPEN or UNDER_ANALYSIS non-conformities can be cancelled");
        }
        nc.setStatus(NcStatus.CANCELLED);
        return toResponse(repository.save(nc));
    }

    /**
     * Écarte une réclamation examinée et jugée non fondée.
     *
     * <p>Réservé aux écarts signalés du DEHORS. Un constat qu'on a fait soi-même
     * ne se rejette pas : on le résout, on le clôt, ou on l'annule. Le refus est
     * porté ici et non par l'écran seul, faute de quoi un appel direct à l'API
     * contournerait la règle.
     *
     * <p>Depuis {@code OPEN} ou {@code UNDER_ANALYSIS} seulement : une réclamation
     * déjà résolue ou clôturée a reçu une réponse, et la reprendre en rejet
     * réécrirait l'histoire que le client a lue.
     */
    public NcDto.Response reject(UUID id, NcDto.RejectRequest request) {
        NonConformity nc = load(id);
        if (nc.getOrigin() != NcOrigin.EXTERNAL) {
            throw new NcStateException(
                    "Only an EXTERNAL non-conformity can be rejected: an internal finding is"
                    + " resolved, closed, or cancelled");
        }
        if (nc.getStatus() != NcStatus.OPEN && nc.getStatus() != NcStatus.UNDER_ANALYSIS) {
            throw new NcStateException(
                    "Only OPEN or UNDER_ANALYSIS non-conformities can be rejected");
        }
        nc.setStatus(NcStatus.REJECTED);
        nc.setRejectionReason(request.reason().trim());
        nc.setRejectedAt(Instant.now());
        return toResponse(repository.save(nc));
    }

    /**
     * REPREND un écart refermé, et dit pourquoi.
     *
     * <p>Un écart revient : la récidive se constate après la clôture, le client
     * relance, un constat avait été écarté à tort. Sans cette reprise, il fallait
     * ouvrir un second écart -- qui perdait l'analyse de cause, les actions déjà
     * menées et l'équipe du premier, et comptait deux fois le même problème dans
     * les indicateurs.
     *
     * <p>Depuis les QUATRE états refermés : {@code RESOLVED}, {@code CLOSED},
     * {@code CANCELLED}, {@code REJECTED}. Un écart déjà en cours ne se rouvre
     * pas -- il n'est pas fermé. Le refus est ici et non dans l'écran seul :
     * l'API est publique (§13.1).
     *
     * <p>Retour à {@code OPEN}, le début de l'instruction. Pas à
     * {@code ACTION_DEFINED} : un écart qui revient est un écart dont la cause
     * racine ou l'action a manqué, et reprendre à l'étape d'après ferait sauter
     * précisément l'étape qui a failli.
     *
     * <p>RIEN n'est remis à zéro : ni {@code resolvedAt}, ni {@code closedAt}, ni
     * {@code rejectedAt}, ni les notes qui les accompagnent. Ce sont des faits
     * datés, et la réponse que le client a lue ne se réécrit pas. Le statut, lui,
     * dit où en est l'écart aujourd'hui, et {@code reopenedAt} est le fait le
     * plus récent -- c'est celui que le bandeau de la fiche montre.
     */
    public NcDto.Response reopen(UUID id, NcDto.ReopenRequest request) {
        NonConformity nc = load(id);
        if (!EST_REFERME.contains(nc.getStatus())) {
            throw new NcStateException(
                    "Only a RESOLVED, CLOSED, CANCELLED or REJECTED non-conformity can be"
                    + " reopened: this one is " + nc.getStatus());
        }
        nc.setStatus(NcStatus.OPEN);
        // Motif facultatif : la date de reprise, elle, est posée dans tous les
        // cas. C'est le FAIT qui compte pour le taux de récidive ; son
        // explication est un plus, pas une condition.
        nc.setReopenReason(vide(request.reason()));
        nc.setReopenedAt(Instant.now());
        return toResponse(repository.save(nc));
    }

    /**
     * Ouvre la CAPA de cette NC (§4.3, ADR 0088) : le dossier ET son action
     * unique, saisis dans la fenêtre commune, puis pose {@code capa_case_id}.
     *
     * <p>La source n'est pas lue dans le corps : c'est cette NC, par sa
     * référence. Une seconde ouverture est refusée — une NC a une CAPA, qui porte
     * une action.
     *
     * <p><b>Ouvrir la CAPA, c'est définir l'action.</b> Un écart en cours
     * d'analyse passe donc à {@link NcStatus#ACTION_DEFINED} du même geste. Les
     * deux étaient séparés : il fallait ouvrir le dossier, puis cliquer
     * « définir l'action » pour un seul acte réel, et l'écart restait affiché « en
     * analyse » alors que son action était écrite, datée et assignée. Le franchir
     * ICI plutôt que depuis l'écran garde l'invariant dans le domaine et le rend
     * atomique : un second appel ne peut pas arriver entre les deux.
     *
     * <p>Seulement depuis {@code UNDER_ANALYSIS} : une CAPA ouverte sur un écart
     * à peine déclaré n'autorise pas à sauter l'analyse, et un écart déjà résolu
     * ne revient pas en arrière.
     */
    public NcDto.Response escalateToCapa(UUID id, CapaDto.OpenCaseRequest request) {
        // Sous verrou : un double clic ou deux onglets ne doivent pas ouvrir deux
        // dossiers dont le second écraserait le lien du premier.
        NonConformity nc = loadForUpdate(id);
        if (nc.getCapaCaseId() != null) {
            throw new NcStateException("Non-conformity already escalated to CAPA " + nc.getCapaCaseId());
        }
        // La source DIT L'ORIGINE de l'écart : un dossier né d'une réclamation
        // client s'affichait « Non-conformité interne », sur l'écran même qui
        // sert à répondre à ce client.
        CapaDto.CaseResponse capa = capaService.openCase(
                request, sourceTypeDe(nc.getOrigin()), nc.getReference());
        nc.setCapaCaseId(capa.id());
        if (nc.getStatus() == NcStatus.UNDER_ANALYSIS) {
            nc.setStatus(NcStatus.ACTION_DEFINED);
        }
        return toResponse(repository.save(nc));
    }

    /** Interne ou externe : la source du dossier reprend l'origine de l'écart. */
    private static CapaSourceType sourceTypeDe(NcOrigin origin) {
        return NcOrigin.orDefault(origin) == NcOrigin.EXTERNAL
                ? CapaSourceType.EXTERNAL_NON_CONFORMITY
                : CapaSourceType.NON_CONFORMITY;
    }

    /**
     * Ouvre, depuis cet écart, la méthode qui le traitera (§3.6) : un cycle PDCA
     * ou un projet DMAIC.
     *
     * <p>C'est le chemin qui manquait. Un écart partait en CAPA — une action
     * corrective et sa vérification d'efficacité — mais la CAPA ne couvre pas
     * tout : un écart qui révèle un procédé instable demande des mesures et une
     * phase de maîtrise, un écart qui révèle une pratique à corriger demande un
     * cycle. Ces deux chemins existaient, sans porte depuis l'écart.
     *
     * <p>La gravité propose la méthode ({@link NcMethod#fromSeverity}) ; la
     * requête peut en imposer une autre. Le cycle ou le projet cite l'écart dans
     * son intitulé et dans son énoncé : ouvert seul, il ne saurait plus d'où il
     * vient, et la trace qui relie la cause à son traitement serait perdue.
     *
     * <p>Une seule conversion par écart, et ce n'est pas une limite technique :
     * deux dossiers ouverts sur le même écart le traiteraient deux fois, et
     * chacun compterait dans les indicateurs. Un écart écarté
     * ({@link NcStatus#REJECTED}) ne se convertit pas non plus — on a jugé qu'il
     * n'y avait rien à traiter.
     *
     * @return la fiche de l'écart, portant désormais le lien vers ce qui le traite
     * @throws NcStateException si l'écart est déjà converti, ou a été écarté
     */
    public NcDto.Response convert(UUID id, NcDto.ConvertRequest request) {
        // Sous verrou : deux onglets ne doivent pas ouvrir deux cycles dont le
        // second effacerait le lien du premier.
        NonConformity nc = loadForUpdate(id);
        if (nc.getPdcaCycleId() != null) {
            throw new NcStateException(
                    "Non-conformity already converted to PDCA cycle " + nc.getPdcaCycleId());
        }
        if (nc.getDmaicProjectId() != null) {
            throw new NcStateException(
                    "Non-conformity already converted to DMAIC project " + nc.getDmaicProjectId());
        }
        if (nc.getStatus() == NcStatus.REJECTED) {
            throw new NcStateException("A rejected non-conformity has nothing left to treat");
        }

        NcMethod method = request.method() != null
                ? request.method()
                : NcMethod.fromSeverity(nc.getSeverity());
        if (method == NcMethod.DMAIC) {
            DmaicDto.ProjectResponse projet = dmaicService.createProject(
                    new DmaicDto.CreateProjectRequest(
                            tronque("DMAIC — " + nc.getTitle(), TITRE_MAX),
                            enonce(nc),
                            "Supprimer la cause de l'écart " + nc.getReference()
                                    + " et maintenir le procédé dans ses limites.",
                            request.pilotId(), null, request.dueDate(),
                            null, null, null, null, null));
            nc.setDmaicProjectId(projet.id());
        } else {
            PdcaDto.CycleResponse cycle = pdcaService.createCycle(
                    new PdcaDto.CreateCycleRequest(
                            tronque("PDCA — " + nc.getTitle(), TITRE_MAX),
                            enonce(nc), request.pilotId()));
            nc.setPdcaCycleId(cycle.id());
        }
        return toResponse(repository.save(nc));
    }

    /**
     * Ce que le cycle ou le projet reprend de l'écart : sa référence, sa gravité
     * et sa description.
     *
     * <p>La description n'est pas recopiée au hasard : c'est elle que le pilote
     * lit en ouvrant le dossier, et la lui faire ressaisir produirait deux
     * énoncés du même problème, qui divergeraient à la première correction.
     */
    private static String enonce(NonConformity nc) {
        StringBuilder texte = new StringBuilder()
                .append("Issu de la non-conformité ").append(nc.getReference())
                .append(" (gravité ").append(nc.getSeverity()).append(") : ")
                .append(nc.getTitle()).append('.');
        if (nc.getDescription() != null && !nc.getDescription().isBlank()) {
            texte.append(' ').append(nc.getDescription().strip());
        }
        if (nc.getZone() != null && !nc.getZone().isBlank()) {
            texte.append(" Zone : ").append(nc.getZone().strip()).append('.');
        }
        return tronque(texte.toString(), ENONCE_MAX);
    }

    /** Les intitulés sont bornés en base ; un titre d'écart long ne doit pas faire échouer la conversion. */
    /**
     * Une valeur de texte telle qu'on la RANGE : vidée de ses blancs, et nulle
     * quand il ne reste rien.
     *
     * <p>« Enregistré, mais vide » et « jamais renseigné » doivent se lire
     * pareil. Sans cela, un champ qu'on a ouvert puis laissé en blanc rendait une
     * chaîne vide, que l'écran affichait comme une valeur -- un nom de client
     * invisible mais présent, qu'aucun filtre ne retrouvait.
     */
    private static String vide(String valeur) {
        if (valeur == null) {
            return null;
        }
        String net = valeur.trim();
        return net.isEmpty() ? null : net;
    }

    private static String tronque(String valeur, int max) {
        if (valeur == null) {
            return null;
        }
        String v = valeur.strip();
        return v.length() <= max ? v : v.substring(0, max - 1).strip() + "…";
    }

    // --- helpers ---

    /**
     * {@code Int-NC-{année}-{séquence}} ou {@code Ext-NC-{année}-{séquence}},
     * avec garde anti-collision.
     *
     * <p>La référence DIT L'ORIGINE. Toutes les fiches portaient {@code NC-2026-0017},
     * qu'il s'agisse d'un constat d'autocontrôle ou d'une réclamation client : le
     * numéro cité dans un courriel, une réunion ou un rapport d'audit ne disait
     * pas de quel registre il venait, et deux écarts de nature très différente se
     * suivaient dans la même suite. Les réclamations clients commencent par
     * {@code Ext-}, les constats internes par {@code Int-}, et les écarts
     * fournisseurs par {@code Sup-} dans leur propre registre.
     *
     * <p>Une suite par préfixe : {@code Int-NC-2026-0001} et {@code Ext-NC-2026-0001}
     * coexistent, chacune comptant ses propres fiches. Les fiches antérieures
     * gardent leur référence {@code NC-…} — une référence déjà citée ailleurs ne
     * se réécrit pas.
     */
    private String generateReference(UUID tenantId, NcOrigin origin) {
        String prefix = NcReferencePrefix.of(origin) + Instant.now().atZone(ZoneOffset.UTC).getYear() + "-";
        long next = repository.countByTenantIdAndReferenceStartingWith(tenantId, prefix) + 1;
        String reference;
        do {
            reference = prefix + String.format("%04d", next);
            next++;
        } while (repository.existsByTenantIdAndReference(tenantId, reference));
        return reference;
    }

    private NonConformity loadForUpdate(UUID id) {
        UUID tenantId = requireTenantId();
        Optional<UUID> seulement = NcScope.restriction(scope);
        return repository.findForUpdateByIdAndTenantId(id, tenantId)
                .filter(nc -> NcScope.sees(seulement, nc))
                .orElseThrow(() -> new NcNotFoundException(id));
    }

    private NonConformity load(UUID id) {
        UUID tenantId = requireTenantId();
        // Hors de portée, la fiche n'existe pas : ni lecture ni action (ADR 0081).
        Optional<UUID> seulement = NcScope.restriction(scope);
        return repository.findByIdAndTenantId(id, tenantId)
                .filter(nc -> NcScope.sees(seulement, nc))
                .orElseThrow(() -> new NcNotFoundException(id));
    }

    private UUID requireTenantId() {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        return UUID.fromString(TenantContext.getTenantId());
    }

    /**
     * La queue d'un refus : « : Remplacer le joint, Auditer le fournisseur »,
     * ou RIEN quand il n'y a aucun nom a donner.
     *
     * <p>Le DECOMPTE du refus porte sur tous les dossiers en cause, portee
     * comprise -- un invariant ne depend pas de qui regarde. Les NOMS, eux,
     * sont ceux que ce lecteur a le droit de voir : enumerer les autres les
     * divulguait par un message d'erreur, alors que leur propre fiche les
     * refuse au meme lecteur (ADR 0081). Un lecteur qui n'en voit aucun lit
     * donc le decompte seul, qui lui reste juste.
     */
    private static String nommes(List<String> titres) {
        return titres.isEmpty() ? "" : ": " + String.join(", ", titres);
    }

    private NcDto.Response toResponse(NonConformity nc) {
        return toResponse(nc, equipeDe(nc), blocages(nc), dossiersDe(nc));
    }

    private NcDto.Response toResponse(NonConformity nc, List<NcDto.TeamMemberRef> equipe) {
        // Une ligne de liste ne montre ni les motifs ni les dossiers : les
        // calculer coûterait des requêtes par ligne pour une information qu'on
        // n'y lit pas.
        return toResponse(nc, equipe, List.of(), List.of());
    }

    /**
     * Les dossiers CAPA qui traitent cet écart, du plus ancien au plus récent.
     *
     * <p>TOUS, pas seulement celui que porte {@code capa_case_id} : un second
     * dossier ouvert depuis la liste en citant la référence de l'écart ne
     * remplace pas ce lien (ADR 0121), et ses actions retenaient donc la
     * clôture sans apparaître nulle part sur la fiche. La fiche montre
     * désormais le même ensemble que celui dont dépend le refus.
     *
     * <p>Rien à chercher sans référence ni lien : un écart à peine déclaré n'a
     * pas de dossier, et la requête serait vide par construction.
     */
    private List<NcDto.CapaCaseRef> dossiersDe(NonConformity nc) {
        if (nc.getCapaCaseId() == null && nc.getReference() == null) {
            return List.of();
        }
        return capaService.casesOf(nc.getCapaCaseId(), nc.getReference()).stream()
                .map(c -> new NcDto.CapaCaseRef(c.id(), c.title(),
                        c.status() == null ? null : c.status().name(),
                        c.effectivenessComment(),
                        c.blockingActions().stream()
                                .map(a -> new NcDto.BlockingAction(
                                        a.id(), a.title(), a.reason().name()))
                                .toList(),
                        c.containmentOnly(), c.preventiveOnly()))
                .toList();
    }

    /**
     * Ce qui s'oppose à l'avancement de cet écart, à l'étape où il est.
     *
     * <p>Seule l'étape COURANTE est instruite. Lister les obstacles d'une étape
     * qu'on n'a pas atteinte reviendrait à reprocher à l'utilisateur de ne pas
     * avoir fait ce qu'on ne lui propose pas encore, et chaque motif coûte des
     * requêtes.
     *
     * <p>Un écart terminé ne renvoie rien : plus rien ne s'y oppose, et afficher
     * des obstacles sur une fiche close donnerait à croire qu'il faut encore
     * agir.
     */
    private List<NcDto.Blocker> blocages(NonConformity nc) {
        if (nc.getStatus() == NcStatus.ACTION_DEFINED) {
            if (sansDossier(nc)) {
                return List.of(new NcDto.Blocker(NcBlockerCode.NO_CAPA_CASE, 0));
            }
            // LE MOTIF COMPTE LES ACTIONS, et non les dossiers qui les portent.
            // « 2 dossiers CAPA portent encore des actions à mener » disait où
            // chercher sans dire combien de gestes restaient, et le code du motif
            // annonçait pourtant des actions. Le décompte porte sur TOUS les
            // dossiers, hors portée compris (ADR 0081).
            //
            // Le refus de {@code resolve}, lui, garde sa condition sur l'ÉTAT des
            // dossiers : un dossier hérité sans aucune action resterait bloquant
            // sans qu'aucune action ne soit à nommer, et le bandeau se taira sur
            // ce seul cas plutôt que d'annoncer « 0 action ».
            long ouvertes = capaService.unexecutedActionCountFor(
                    nc.getCapaCaseId(), nc.getReference());
            // LE MOTIF NOMME CE QU'IL COMPTE, dans la limite de ce que ce
            // lecteur peut lire. « 1 action est encore ouverte » obligeait à
            // descendre au D5 pour savoir laquelle, et avec trois actions à
            // les comparer une à une. Les titres hors portée restent tus : le
            // décompte les garde, la liste non (ADR 0081).
            return ouvertes == 0 ? List.of()
                    : List.of(new NcDto.Blocker(NcBlockerCode.CAPA_ACTIONS_TO_CARRY_OUT, ouvertes,
                            capaService.unexecutedActionNamesInScopeFor(
                                    nc.getCapaCaseId(), nc.getReference())));
        }
        if (nc.getStatus() == NcStatus.RESOLVED) {
            List<NcDto.Blocker> motifs = new ArrayList<>();
            long enTravail = capaService.unsettledCasesFor(
                    nc.getCapaCaseId(), nc.getReference()).size();
            if (enTravail > 0) {
                motifs.add(new NcDto.Blocker(NcBlockerCode.CAPA_CASES_UNSETTLED, enTravail));
            }
            motifs.addAll(blocagesDeRisque(nc));
            return List.copyOf(motifs);
        }
        return List.of();
    }

    /**
     * CE QUE L'ANALYSE DE RISQUE RETIENT ENCORE.
     *
     * <p>Un écart déclaré impactant le PFMEA ou le plan de surveillance ne se
     * clôt pas tant que la révision correspondante n'est pas actée : un défaut
     * survenu pour de bon et une analyse de risque qui l'ignore encore se
     * contredisent sur la même page (IATF 16949 — toute non-conformité se
     * répercute sur la PFMEA et le plan de surveillance).
     *
     * <p>Le motif ne naît pas d'une règle que l'écran devine : il naît de la
     * RÉPONSE donnée à la question. {@code null} — la question n'a pas
     * encore été posée — ne bloque rien : c'est la clôture elle-même qui la
     * pose, et un motif affiché avant qu'on ait demandé reprocherait de
     * n'avoir pas fait ce qu'on ne propose pas encore.
     *
     * <p>Ce n'est pas une impasse : une réponse se corrige. Un produit sans
     * PFMEA n'a pas de révision à acter, et la sortie est de répondre
     * « non » — ce qui est vrai — pas de forcer la clôture.
     *
     * <p>LU PAR LES DEUX CHEMINS qui en dépendent — le motif annoncé avant
     * le clic, et le refus au clic — pour que l'écran et le serveur ne
     * puissent pas diverger.
     */
    /** Le méme verrou, rédigé : un motif se compte, un refus se lit. */
    /**
     * LA SECONDE QUESTION SE POSE DÈS QUE L'IMPACT EST DÉCLARÉ.
     *
     * <p>Exigée au serveur et pas seulement à l'écran : un appel direct à l'API
     * contournerait sinon la question, et c'est précisément le trou qu'on
     * ferme — on pouvait clore un écart en déclarant un impact sans jamais dire
     * si le document avait bougé.
     *
     * <p>Rien n'est exigé quand l'impact est « non » : une question qu'on ne
     * pose pas n'a pas de réponse à donner. Une réponse envoyée malgré tout
     * n'est pas refusée, elle est ignorée à l'enregistrement — refuser ferait
     * échouer un écran qui garde un ancien choix en mémoire sans que l'utilisateur
     * y puisse rien.
     */
    private void exigeLaReponseSurLaMiseAJour(NcDto.CloseRequest request) {
        if (Boolean.TRUE.equals(request.pfmeaImpacted()) && request.pfmeaUpdated() == null) {
            throw new NcValidationException(
                    "pfmeaUpdated is required when pfmeaImpacted is true");
        }
        if (Boolean.TRUE.equals(request.controlPlanImpacted())
                && request.controlPlanUpdated() == null) {
            throw new NcValidationException(
                    "controlPlanUpdated is required when controlPlanImpacted is true");
        }
    }

    private List<String> retientLaCloture(NonConformity nc) {
        return blocagesDeRisque(nc).stream()
                .map(b -> switch (b.code()) {
                    case PFMEA_REVISION_REQUIRED ->
                            "Le PFMEA du produit attend sa révision pour cet écart.";
                    case CONTROL_PLAN_REVISION_REQUIRED ->
                            "Le plan de surveillance attend sa révision pour cet écart.";
                    case PFMEA_UPDATE_REQUIRED ->
                            "Le PFMEA du produit a été déclaré impacté et non mis à jour.";
                    case CONTROL_PLAN_UPDATE_REQUIRED ->
                            "Le plan de surveillance a été déclaré impacté et non mis à jour.";
                    default -> "Un prérequis d'analyse de risque n'est pas satisfait.";
                })
                .toList();
    }

    private List<NcDto.Blocker> blocagesDeRisque(NonConformity nc) {
        UUID tenant = nc.getTenantId();
        List<NcDto.Blocker> motifs = new ArrayList<>();
        // ON N'ATTEND QUE CE QUI EXISTE (ADR 0148). Repondre « oui » ne cree
        // aucune proposition de revision : elles naissent d'evenements
        // (creation de l'ecart, cloture d'un dossier) et seulement pour un
        // ecart rattache a un PRODUIT. Exiger une acceptation sans qu'aucune
        // proposition n'ait jamais ete emise posait donc un verrou qu'aucun
        // geste de la plateforme ne pouvait ouvrir : un ecart sans produit
        // declare impactant ne se cloturait plus jamais, et la seule issue
        // etait de revenir mentir sur la reponse.
        //
        // La question juste n'est pas « a-t-on revise ? » mais « une revision
        // est-elle sur la table et sans reponse ? ». Une proposition acceptee
        // ne retient rien, une proposition rejetee non plus -- la decision est
        // prise --, et l'absence de proposition ne retient rien car il n'y a
        // rien a trancher. La reponse d'impact reste ecrite et part au rapport.
        //
        // S'AJOUTE DEPUIS : le document declare impacte et declare NON mis a
        // jour. L'ADR 0148 fermait un verrou sans cle ; il laissait en echange
        // la cloture passer sur un PFMEA qui n'avait pas bouge, puisque
        // repondre « oui » ne cree aucune proposition. La cle manquante n'est
        // pas une proposition a accepter : c'est le declarant qui met le
        // document a jour, puis le dit. Les deux motifs coexistent -- ils se
        // levent par deux gestes differents.
        if (Boolean.FALSE.equals(nc.getPfmeaUpdated())) {
            motifs.add(new NcDto.Blocker(NcBlockerCode.PFMEA_UPDATE_REQUIRED, 1));
        }
        if (Boolean.FALSE.equals(nc.getControlPlanUpdated())) {
            motifs.add(new NcDto.Blocker(NcBlockerCode.CONTROL_PLAN_UPDATE_REQUIRED, 1));
        }
        if (Boolean.TRUE.equals(nc.getPfmeaImpacted())
                && riskRevisions.pfmeaRevisionPendingFor(tenant, nc.getId())) {
            motifs.add(new NcDto.Blocker(NcBlockerCode.PFMEA_REVISION_REQUIRED, 1));
        }
        if (Boolean.TRUE.equals(nc.getControlPlanImpacted())
                && riskRevisions.controlPlanRevisionPendingFor(tenant, nc.getId())) {
            motifs.add(new NcDto.Blocker(NcBlockerCode.CONTROL_PLAN_REVISION_REQUIRED, 1));
        }
        return List.copyOf(motifs);
    }

    /**
     * Aucun dossier CAPA ne traite cet écart ?
     *
     * <p>Lu par les deux chemins qui en dépendent — le motif annoncé avant le
     * clic, et le refus du clic — pour qu'ils ne puissent pas répondre
     * différemment à la même question.
     *
     * <p>Question posée HORS PORTÉE ({@code hasAnyCaseFor}, et non
     * {@code casesOf}) : c'est un invariant, et il doit compter les dossiers
     * qu'on ne voit pas. Sous portée, un lecteur restreint à ses propres
     * dossiers (ADR 0081) se serait vu refuser la résolution, et annoncer
     * qu'aucune action n'est inscrite, là où un responsable qualité en voyait
     * trois. La réponse ne sort qu'en booléen : aucun titre, aucun identifiant
     * de dossier hors de portée ne transite par ce chemin.
     */
    private boolean sansDossier(NonConformity nc) {
        return !capaService.hasAnyCaseFor(nc.getCapaCaseId(), nc.getReference());
    }

    private NcDto.Response toResponse(NonConformity nc, List<NcDto.TeamMemberRef> equipe,
                                      List<NcDto.Blocker> blocages,
                                      List<NcDto.CapaCaseRef> dossiers) {
        return new NcDto.Response(
                nc.getId(), nc.getTenantId(), nc.getReference(), nc.getTitle(), nc.getDescription(),
                nc.getCategory(), nc.getSubcategoryCode(), nc.getSeverity(), nc.getStatus(),
                nc.getOrigin(), nc.getDetectedAt(),
                nc.getZone(), nc.getGeoLat(), nc.getGeoLng(), nc.getPhotoUrls(),
                nc.getReporterId(), nc.getReporterName(), nc.getProductId(),
                nc.getCustomerName(), nc.getBatchNumber(), nc.getFmeaItemId(),
                nc.getCapaCaseId(), nc.getPdcaCycleId(), nc.getDmaicProjectId(),
                nc.getRootCause(), nc.getResolutionNote(),
                nc.getResolvedAt(), nc.getClosedAt(),
                nc.getRejectionReason(), nc.getRejectedAt(),
                nc.getReopenedAt(), nc.getReopenReason(),
                nc.getSentBackAt(), nc.getSentBackReason(),
                nc.getSentBackById(), nc.getSentBackByName(),
                nc.getResolvedById(), nc.getResolvedByName(),
                nc.getClosedById(), nc.getClosedByName(),
                nc.getValidatorId(), nc.getValidatorName(),
                nc.getPfmeaImpacted(), nc.getControlPlanImpacted(),
                nc.getPfmeaUpdated(), nc.getControlPlanUpdated(),
                nc.getCreatedAt(), nc.getUpdatedAt(),
                equipe, blocages, dossiers, nc.getCauseAnalysisComment(), nc.getManufacturedOn());
    }

    // ---------- L'équipe en charge (D1 du 8D) ----------

    /** L'équipe d'un écart, dans son ordre de saisie. */
    private List<NcDto.TeamMemberRef> equipeDe(NonConformity nc) {
        return teamMembers.findByTenantIdAndNcIdOrderByPositionAsc(nc.getTenantId(), nc.getId())
                .stream()
                .map(m -> new NcDto.TeamMemberRef(m.getAccountId(), m.getDisplayName()))
                .toList();
    }

    /** Les équipes de plusieurs écarts, en une requête, rangées par écart. */
    private Map<UUID, List<NcDto.TeamMemberRef>> equipesDe(UUID tenantId, List<UUID> ncIds) {
        if (ncIds.isEmpty()) {
            return Map.of();
        }
        return teamMembers.findByTenantIdAndNcIdInOrderByPositionAsc(tenantId, ncIds).stream()
                .collect(Collectors.groupingBy(NcTeamMember::getNcId, LinkedHashMap::new,
                        Collectors.mapping(
                                m -> new NcDto.TeamMemberRef(m.getAccountId(), m.getDisplayName()),
                                Collectors.toList())));
    }

    /**
     * Écrit l'équipe d'un écart, en remplaçant celle qui s'y trouvait.
     *
     * <p>Remplacement complet et non fusion : l'écran envoie la liste telle
     * qu'elle doit être, et fusionner rendrait impossible de retirer quelqu'un.
     * L'ordre reçu est conservé — le premier nommé pilote.
     *
     * <p>Les doublons d'une même personne sont écartés : la contrainte d'unicité
     * de la base refuserait la deuxième ligne, et un 400 pour un double-clic dans
     * un sélecteur n'apprendrait rien à personne.
     */
    private void remplacerEquipe(UUID tenantId, UUID ncId, List<NcDto.TeamMemberRef> membres) {
        teamMembers.deleteByTenantIdAndNcId(tenantId, ncId);
        teamMembers.flush();
        Set<String> deja = new LinkedHashSet<>();
        int rang = 0;
        for (NcDto.TeamMemberRef membre : membres) {
            String compte = membre.accountId().strip();
            if (compte.isEmpty() || !deja.add(compte)) {
                continue;
            }
            NcTeamMember ligne = new NcTeamMember();
            ligne.setTenantId(tenantId);
            ligne.setNcId(ncId);
            ligne.setAccountId(compte);
            ligne.setDisplayName(membre.displayName().strip());
            ligne.setPosition(rang++);
            teamMembers.save(ligne);
        }
    }

    // ---------- Statistiques ----------

    /**
     * Dénombrements par statut, pour les tuiles d'en-tête d'une liste de NC.
     *
     * <p>Le périmètre suit l'ÉCRAN : la liste interne compte les NC internes,
     * l'externe les externes. Un total toutes origines confondues au-dessus
     * d'une liste filtrée serait un chiffre juste au mauvais endroit — donc un
     * chiffre faux pour qui le lit.
     *
     * @param origin l'origine à compter, ou {@code null} pour les deux
     */
    @Transactional(readOnly = true)
    public NcDto.NcStatistics statistics(NcOrigin origin) {
        UUID tenantId = requireTenantId();
        Optional<UUID> seulement = NcScope.restriction(scope);
        if (seulement.isPresent()) {
            return statisticsOf(tenantId, origin, seulement.get());
        }
        return new NcDto.NcStatistics(
                tenantId,
                origin,
                origin == null
                        ? repository.countByTenantId(tenantId)
                        : repository.countByTenantIdAndOrigin(tenantId, origin),
                compte(tenantId, origin, NcStatus.OPEN),
                compte(tenantId, origin, NcStatus.UNDER_ANALYSIS),
                compte(tenantId, origin, NcStatus.ACTION_DEFINED),
                compte(tenantId, origin, NcStatus.RESOLVED),
                compte(tenantId, origin, NcStatus.CLOSED),
                compte(tenantId, origin, NcStatus.CANCELLED),
                compte(tenantId, origin, NcStatus.REJECTED));
    }

    /**
     * Les tuiles comptent le même périmètre que le tableau (ADR 0081) : sans
     * « voir toutes les NC », seulement celles que l'utilisateur a déclarées.
     */
    private NcDto.NcStatistics statisticsOf(UUID tenantId, NcOrigin origin, UUID moi) {
        Function<NcStatus, Long> compter = status -> repository.count((root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("tenantId"), tenantId));
            p.add(cb.equal(root.get("reporterId"), moi));
            if (origin != null) p.add(cb.equal(root.get("origin"), origin));
            if (status != null) p.add(cb.equal(root.get("status"), status));
            return cb.and(p.toArray(new Predicate[0]));
        });
        return new NcDto.NcStatistics(tenantId, origin, compter.apply(null),
                compter.apply(NcStatus.OPEN), compter.apply(NcStatus.UNDER_ANALYSIS),
                compter.apply(NcStatus.ACTION_DEFINED), compter.apply(NcStatus.RESOLVED),
                compter.apply(NcStatus.CLOSED), compter.apply(NcStatus.CANCELLED), compter.apply(NcStatus.REJECTED));
    }

    /** Un statut, dans le périmètre demandé. */
    private long compte(UUID tenantId, NcOrigin origin, NcStatus status) {
        return origin == null
                ? repository.countByTenantIdAndStatus(tenantId, status)
                : repository.countByTenantIdAndOriginAndStatus(tenantId, origin, status);
    }
}
