package com.openlab.qualitos.quality.nonconformity;

import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.authz.web.RequiresPermission;
import com.openlab.qualitos.quality.capa.CapaDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import com.openlab.qualitos.quality.nonconformity.recurrence.application.RecurrenceService;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ProductionReference;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.RecurrenceDeclaration;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/nc")
@Validated
public class NcController {

    private final NcService service;
    private final RecurrenceService recurrence;

    public NcController(NcService service, RecurrenceService recurrence) {
        this.service = service;
        this.recurrence = recurrence;
    }

    @GetMapping
    public Page<NcDto.Response> list(
            /**
             * Un statut, PLUSIEURS, ou aucun.
             *
             * <p>« Ouvertes » n'est pas un statut mais un ensemble : un ecart
             * qu'on instruit passe par UNDER_ANALYSIS, ACTION_DEFINED puis
             * RESOLVED sans avoir quitte le travail en cours. Le filtre
             * repetait `status=OPEN` et ne rendait que le premier de ces
             * quatre : l'ecart sur lequel on venait de definir une action
             * disparaissait de la liste des ouvertes, alors que c'est
             * precisement celui qu'on suit.
             *
             * <p>Repete dans l'URL -- `status=OPEN&status=RESOLVED` -- et non
             * joint par des virgules : c'est la forme que Spring lie seul, et
             * celle qu'un client HTTP ecrit sans convention a connaitre.
             */
            @RequestParam(required = false) List<NcStatus> status,
            @RequestParam(required = false) NcSeverity severity,
            @RequestParam(required = false) NcCategory category,
            /** La nature fine de l'écart, par son code de catalogue. */
            @RequestParam(required = false) String subcategoryCode,
            /** Interne ou externe. Absent = les deux (§4.3). */
            @RequestParam(required = false) NcOrigin origin,
            /** Les NC d'un produit : l'onglet « NC liées » de sa fiche s'en sert. */
            @RequestParam(required = false) UUID productId,
            /**
             * La recherche par référence ou par intitulé, menée EN BASE.
             *
             * <p>L'écran filtrait la page déjà reçue : chercher une référence qui
             * n'était pas sur la page affichée ne rendait rien, et l'écart
             * existait pourtant. Une recherche qui dépend de la page où l'on se
             * trouve n'est pas une recherche.
             * <p>Bornée : au-delà, ce n'est plus une référence ni un intitulé qu'on
             * cherche, et un motif très long ferait travailler la base pour rien.
             */
            @RequestParam(required = false) @Size(max = 100) String q,
            /**
             * Le registre se lit du plus récent au plus ancien.
             *
             * <p>Sans tri demandé, la base rendait les écarts dans l'ordre où
             * elle les trouvait : l'écart ouvert il y a cinq minutes pouvait
             * paraître entre deux de la semaine passée, et la première page ne
             * répondait plus à « qu'est-ce qui vient d'arriver ».
             *
             * <p>Sur la CRÉATION et non sur la détection : la date de détection
             * est saisie à la main, se corrige après coup et peut précéder de
             * longtemps le signalement ; trier dessus ferait remonter un écart
             * ancien déclaré aujourd'hui, ou descendre celui qu'on vient
             * d'écrire. L'horodatage de création, lui, est celui du registre.
             *
             * <p>C'est un DÉFAUT : un `sort` explicite dans la requête le
             * remplace, et les écrans qui en demandent un gardent le leur.
             */
            @PageableDefault(size = 20, sort = "createdAt",
                             direction = Sort.Direction.DESC) Pageable pageable) {
        return service.findAll(status, severity, category, subcategoryCode, origin, productId, q, pageable);
    }

    /**
     * Cree l'ecart, et enregistre du meme coup la recidive que son declarant a
     * declaree.
     *
     * <p><b>Pourquoi {@code @Transactional} ICI</b> et pas sur les deux services
     * appeles : chacun ouvrirait sinon la sienne, et une panne entre les deux
     * laisserait un ecart cree sans sa date de fabrication -- donc une recidive
     * que plus rien ne permettrait de situer. Poser la transaction au
     * controleur est d'ailleurs la convention du depot (CLAUDE.md §18.3 #5).
     *
     * <p><b>Pourquoi la declaration se CONSTRUIT avant la creation :</b> c'est
     * sa construction qui refuse une case cochee sans date de fabrication. La
     * batir d'abord fait buter la demande avant qu'aucun ecart n'existe, plutot
     * que d'en laisser un derriere soi.
     */
    @PostMapping
    @RequiresPermission(Permission.NC_CREATE)
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public NcDto.Response create(@Valid @RequestBody NcDto.CreateRequest request) {
        RecurrenceDeclaration declaration = RecurrenceDeclaration.of(
                request.previousNcIds(), request.manufacturedOn(),
                referenceDeProduction(request));

        NcDto.Response cree = service.create(request);
        recurrence.declare(cree.id(), declaration);
        return cree;
    }

    /**
     * Le lot OU l'ordre de fabrication, jamais les deux : un atelier identifie
     * sa production par l'un ou par l'autre selon son outil de gestion.
     *
     * <p>Le lot l'emporte quand les deux arrivent, parce que c'est lui que la
     * fiche portait avant ce lot de travail (V171) et qu'il se saisit aussi
     * ailleurs : le prendre en second l'aurait silencieusement remplace.
     */
    private ProductionReference referenceDeProduction(NcDto.CreateRequest request) {
        if (request.batchNumber() != null && !request.batchNumber().isBlank()) {
            return ProductionReference.batch(request.batchNumber());
        }
        if (request.workOrder() != null && !request.workOrder().isBlank()) {
            return ProductionReference.workOrder(request.workOrder());
        }
        return null;
    }

    @GetMapping("/{id}")
    public NcDto.Response get(@PathVariable UUID id) { return service.findById(id); }

    @PutMapping("/{id}")
    @RequiresPermission(Permission.NC_EDIT)
    public NcDto.Response update(@PathVariable UUID id,
                                 @Valid @RequestBody NcDto.UpdateRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/start-analysis")
    @RequiresPermission(Permission.NC_PROCESS)
    public NcDto.Response startAnalysis(@PathVariable UUID id,
                                        @RequestBody(required = false) NcDto.StartAnalysisRequest request) {
        return service.startAnalysis(id, request);
    }

    @PostMapping("/{id}/define-action")
    @RequiresPermission(Permission.NC_PROCESS)
    public NcDto.Response defineAction(@PathVariable UUID id) {
        return service.defineAction(id);
    }

    @PostMapping("/{id}/resolve")
    @RequiresPermission(Permission.NC_PROCESS)
    public NcDto.Response resolve(@PathVariable UUID id,
                                  @Valid @RequestBody(required = false) NcDto.ResolveRequest request) {
        // Corps absent : l'ecran resout d'un seul geste, sans rien reclamer.
        return service.resolve(id, request == null ? new NcDto.ResolveRequest(null) : request);
    }

    /**
     * Clôt l'écart, sous le SECOND REGARD.
     *
     * <p>Avec {@link #sendBack}, l'un des deux points d'entrée du module sans
     * {@code @RequiresPermission}, et c'est volontaire : le droit de clore ne se
     * déduit pas du seul jeton. Il
     * appartient aux rôles de pilotage <b>et</b> à la personne désignée sur CET
     * écart — que l'intercepteur ne peut pas connaître, puisqu'il tranche avant
     * d'avoir lu quel écart est visé.
     *
     * <p>Le contrôle n'est donc pas levé, il est déplacé : {@code
     * NcService.close} refuse par un 403 avant toute autre vérification. Un
     * appelant sans droit ni désignation n'obtient rien de plus qu'ici.
     */
    @PostMapping("/{id}/close")
    public NcDto.Response close(@PathVariable UUID id,
                                @Valid @RequestBody NcDto.CloseRequest request) {
        return service.close(id, request);
    }

    /**
     * RENVOIE le traitement au pilote, message à l'appui, sous le SECOND REGARD.
     *
     * <p>Sans {@code @RequiresPermission}, pour la raison exacte qui vaut à la
     * clôture : la personne désignée sur CET écart porte le second regard sans
     * détenir le rôle, et l'intercepteur tranche avant de savoir quel écart est
     * visé. {@code NcService.sendBack} applique la même porte — clore et
     * renvoyer sont les deux réponses d'un seul acte, et les ouvrir
     * différemment laisserait valider sans pouvoir refuser.
     *
     * <p>Le corps est facultatif : le renvoi se fait sans phrase.
     */
    @PostMapping("/{id}/send-back")
    public NcDto.Response sendBack(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) NcDto.SendBackRequest request) {
        return service.sendBack(id, request == null ? new NcDto.SendBackRequest(null) : request);
    }

    @PostMapping("/{id}/cancel")
    @RequiresPermission(Permission.NC_REJECT)
    public NcDto.Response cancel(@PathVariable UUID id) {
        return service.cancel(id);
    }

    /**
     * Écarte une réclamation externe, motif à l'appui.
     *
     * <p>Le service refuse le geste sur un constat interne : la garde n'est pas
     * seulement à l'écran.
     */
    @PostMapping("/{id}/reject")
    @RequiresPermission(Permission.NC_REJECT)
    public NcDto.Response reject(@PathVariable UUID id,
                                 @Valid @RequestBody NcDto.RejectRequest request) {
        return service.reject(id, request);
    }

    /**
     * REPREND un écart refermé, motif à l'appui.
     *
     * <p>Sous {@link Permission#NC_CLOSE}, et non sous {@code NC_PROCESS} :
     * rouvrir défait une clôture, et défaire un acte demande au moins l'autorité
     * qui permettait de le poser. Sans cela, un utilisateur qui ne peut pas clore
     * un écart pourrait annuler la clôture d'un autre.
     */
    @PostMapping("/{id}/reopen")
    @RequiresPermission(Permission.NC_CLOSE)
    public NcDto.Response reopen(@PathVariable UUID id,
                                 @Valid @RequestBody NcDto.ReopenRequest request) {
        return service.reopen(id, request);
    }

    /**
     * Ouvre la CAPA de la NC, avec son action unique (ADR 0088). Le corps est
     * celui de la fenêtre de création commune ; la source, elle, est la NC.
     */
    @PostMapping("/{id}/escalate-capa")
    @RequiresPermission(Permission.NC_ESCALATE)
    public NcDto.Response escalateToCapa(@PathVariable UUID id,
                                         @Valid @RequestBody CapaDto.OpenCaseRequest request) {
        return service.escalateToCapa(id, request);
    }

    /**
     * Ouvre depuis l'écart le cycle PDCA ou le projet DMAIC qui le traitera
     * (§3.6). Sans méthode dans le corps, la gravité décide.
     *
     * <p>Même permission que l'escalade : le geste est de même nature — l'écart
     * quitte la simple fiche pour un traitement qui engage des personnes et du
     * temps.
     */
    @PostMapping("/{id}/convert")
    @RequiresPermission(Permission.NC_ESCALATE)
    public NcDto.Response convert(@PathVariable UUID id,
                                  @Valid @RequestBody NcDto.ConvertRequest request) {
        return service.convert(id, request);
    }

    /**
     * Dénombrements par statut, pour les tuiles d'en-tête de la liste.
     *
     * <p>{@code origin} suit celle de la liste affichée : les tuiles surmontent
     * un tableau déjà filtré, et doivent compter le même périmètre que lui.
     */
    @GetMapping("/statistics")
    public NcDto.NcStatistics statistics(@RequestParam(required = false) NcOrigin origin) {
        return service.statistics(origin);
    }
}
