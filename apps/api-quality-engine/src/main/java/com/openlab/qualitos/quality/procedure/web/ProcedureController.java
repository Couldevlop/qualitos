package com.openlab.qualitos.quality.procedure.web;

import com.openlab.qualitos.quality.authz.application.RecordScope;
import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.authz.web.RequiresPermission;
import com.openlab.qualitos.quality.common.StepUpGuard;
import com.openlab.qualitos.quality.procedure.application.GenerationOutcome;
import com.openlab.qualitos.quality.procedure.application.ProcedureDto;
import com.openlab.qualitos.quality.procedure.application.ProcedureService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * La surface HTTP de la rédaction de procédures assistée (ADR 0166).
 *
 * <p>Transactions et droits vivent ici ; le service les ignore. Rédiger relève de
 * {@code document.edit} ; lire, demander une modification et signer, de
 * {@code document.acknowledge} — mais sans droit de rédaction, on ne voit que les
 * procédures qu'on a créées ou qu'on doit signer (404 au-delà, ADR 0081), et
 * l'agrégat n'accepte la signature que du compte désigné. Verser dans la GED relève
 * de {@code document.publish}.
 *
 * <p>Chaque signature exige le second facteur : c'est un engagement opposable, et
 * la dernière approuve la procédure, signée en hybride et ancrée (§18.2 #5).
 */
@RestController
@RequestMapping("/api/v1/procedures")
@Tag(name = "Procedures", description = "Procedures drafted with the AI assistant")
public class ProcedureController {

    static final String SIGN_ACTION = "signer une procédure";

    private final ProcedureService service;
    private final RecordScope scope;
    private final StepUpGuard stepUp;

    public ProcedureController(ProcedureService service, RecordScope scope, StepUpGuard stepUp) {
        this.service = service;
        this.scope = scope;
        this.stepUp = stepUp;
    }

    /** Qui rédige voit toutes les procédures du client ; les autres, les leurs. */
    private boolean seesAll() {
        return scope.restrictTo(Permission.DOCUMENT_EDIT).isEmpty();
    }

    @GetMapping("/options")
    @RequiresPermission(Permission.DOCUMENT_ACKNOWLEDGE)
    @Operation(summary = "Closed lists of the new-procedure window")
    public ProcedureDto.Options options() {
        return service.options();
    }

    @GetMapping
    @Transactional(readOnly = true)
    @RequiresPermission(Permission.DOCUMENT_ACKNOWLEDGE)
    @Operation(summary = "Procedures of the tenant, most recently changed first")
    public List<ProcedureDto.Summary> list() {
        return service.list(seesAll());
    }

    /**
     * Le modèle local rend la procédure (201). L'IA rend une tâche de fond (202) dont
     * l'état se lit à {@code /generations/{jobId}} : sa réponse dure plus longtemps que
     * le délai de l'ingress. Sans transaction : le service ouvre les siennes, courtes.
     */
    @PostMapping("/generate")
    @RequiresPermission(Permission.DOCUMENT_EDIT)
    @Operation(summary = "Drafts a procedure from the local template (201), or starts an AI drafting job (202)")
    public ResponseEntity<Object> generate(@RequestBody ProcedureWebDto.GeneratePayload p) {
        GenerationOutcome outcome = service.generate(p.toCommand());
        if (outcome instanceof GenerationOutcome.Started started) {
            ProcedureWebDto.GenerationView job = ProcedureWebDto.GenerationView.of(started.job());
            return ResponseEntity.accepted()
                    .location(URI.create("/api/v1/procedures/generations/" + job.id()))
                    .body(job);
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ProcedureWebDto.View.of(((GenerationOutcome.Drafted) outcome).procedure()));
    }

    // Sans transaction : constater une échéance passée écrit, dans la transaction courte du service.
    @GetMapping("/generations/{jobId}")
    @RequiresPermission(Permission.DOCUMENT_EDIT)
    @Operation(summary = "State of an AI drafting job, for its requester only")
    public ProcedureWebDto.GenerationView generation(@PathVariable UUID jobId) {
        return ProcedureWebDto.GenerationView.of(service.generation(jobId));
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    @RequiresPermission(Permission.DOCUMENT_ACKNOWLEDGE)
    @Operation(summary = "One procedure")
    public ProcedureWebDto.View get(@PathVariable UUID id) {
        return ProcedureWebDto.View.of(service.get(id, seesAll()));
    }

    @PutMapping("/{id}/content")
    @Transactional
    @RequiresPermission(Permission.DOCUMENT_EDIT)
    @Operation(summary = "Replaces the header and the sections; any change invalidates validation and signatures")
    public ProcedureWebDto.View updateContent(@PathVariable UUID id, @RequestBody ProcedureWebDto.ContentPayload p) {
        return ProcedureWebDto.View.of(service.updateContent(id, p.toCommand()));
    }

    @PostMapping("/{id}/sections/{sectionId}/ai-edit")
    @RequiresPermission(Permission.DOCUMENT_EDIT)
    @Operation(summary = "Rewrites one section with the AI")
    public ProcedureWebDto.View aiEdit(@PathVariable UUID id, @PathVariable String sectionId,
                                       @RequestBody ProcedureWebDto.AiEditPayload p) {
        return ProcedureWebDto.View.of(service.aiEditSection(id, sectionId, p.instruction()));
    }

    @PostMapping("/{id}/sections")
    @RequiresPermission(Permission.DOCUMENT_EDIT)
    @Operation(summary = "Adds a section before the revision history, drafted by the AI or empty")
    public ProcedureWebDto.View addSection(@PathVariable UUID id, @RequestBody ProcedureWebDto.AddSectionPayload p) {
        return ProcedureWebDto.View.of(service.addSection(id, p.toCommand()));
    }

    @PostMapping("/{id}/validate")
    @Transactional
    @RequiresPermission(Permission.DOCUMENT_EDIT)
    @Operation(summary = "Validates the draft: ready for signature")
    public ProcedureWebDto.View validate(@PathVariable UUID id) {
        return ProcedureWebDto.View.of(service.validate(id));
    }

    @PostMapping("/{id}/modification-request")
    @Transactional
    @RequiresPermission(Permission.DOCUMENT_ACKNOWLEDGE)
    @Operation(summary = "Asks for a change; validation and signatures are withdrawn")
    public ProcedureWebDto.View requestModification(@PathVariable UUID id,
                                                    @RequestBody ProcedureWebDto.MessagePayload p) {
        return ProcedureWebDto.View.of(service.requestModification(id, p.message(), seesAll()));
    }

    @PutMapping("/{id}/signatories")
    @Transactional
    @RequiresPermission(Permission.DOCUMENT_EDIT)
    @Operation(summary = "Replaces the editable signatory rows; the first one is the pilot")
    public ProcedureWebDto.View replaceSignatories(@PathVariable UUID id,
                                                   @RequestBody ProcedureWebDto.SignatoriesPayload p) {
        return ProcedureWebDto.View.of(service.replaceSignatories(id, p.toCommands()));
    }

    @PostMapping("/{id}/signature-requests")
    @Transactional
    @RequiresPermission(Permission.DOCUMENT_EDIT)
    @Operation(summary = "Requests the signatures of a validated draft")
    public ProcedureWebDto.View requestSignatures(@PathVariable UUID id) {
        return ProcedureWebDto.View.of(service.requestSignatures(id));
    }

    @PostMapping("/{id}/signatories/{signatoryId}/sign")
    @Transactional
    @RequiresPermission(Permission.DOCUMENT_ACKNOWLEDGE)
    @Operation(summary = "The designated signatory signs, with the second factor")
    public ProcedureWebDto.View sign(@PathVariable UUID id, @PathVariable UUID signatoryId,
                                     @RequestBody ProcedureWebDto.SignPayload p) {
        stepUp.require(SIGN_ACTION);
        return ProcedureWebDto.View.of(service.sign(id, signatoryId, p.toCommand()));
    }

    @GetMapping("/{id}/export")
    @Transactional
    @RequiresPermission(Permission.DOCUMENT_ACKNOWLEDGE)
    @Operation(summary = "Exports the document as PDF or Word, from the draft on")
    public ResponseEntity<byte[]> export(@PathVariable UUID id, @RequestParam String format) {
        ProcedureDto.ExportFile file = service.export(id, format, seesAll());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.filename(), StandardCharsets.UTF_8).build().toString())
                .body(file.content());
    }

    @PostMapping("/{id}/publish")
    @Transactional
    @RequiresPermission(Permission.DOCUMENT_PUBLISH)
    @Operation(summary = "Creates the approved procedure in the document management, under a document process")
    public ProcedureWebDto.View publish(@PathVariable UUID id, @RequestBody ProcedureWebDto.PublishPayload p) {
        return ProcedureWebDto.View.of(service.publish(id, p.processId()));
    }
}
