package com.openlab.qualitos.core.offboarding.web;

import com.openlab.qualitos.core.offboarding.application.OffboardingService;
import com.openlab.qualitos.core.offboarding.domain.ErasureCertificate;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * La fin de contrat d'un client, depuis la console de l'éditeur (ADR 0163).
 * {@code SUPER_ADMIN} seul, ici et par la règle d'URL {@code /api/v1/offboarding/**}.
 *
 * <p>L'effacement n'est pas {@code @Transactional}, par exception à §18.3
 * règle 5 : il enchaîne quatre services, et chaque étape faite doit rester
 * enregistrée même si la suivante échoue — une transaction englobante
 * l'oublierait, et la reprise recompterait à zéro ce qui est déjà effacé.
 */
@RestController
@RequestMapping("/api/v1/offboarding/tenants/{tenantId}")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Tenant Offboarding", description = "End of contract: export then certified erasure — Super Admin only")
public class OffboardingController {

    private final OffboardingService service;

    public OffboardingController(OffboardingService service) {
        this.service = service;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "State of the end of contract of a client")
    public ResponseEntity<OffboardingView> get(@PathVariable UUID tenantId) {
        return service.find(tenantId).map(OffboardingView::of).map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/export")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Transactional
    @Operation(summary = "Freeze the client and start building its export archive")
    public OffboardingView startExport(@PathVariable UUID tenantId) {
        return OffboardingView.of(service.startExport(tenantId));
    }

    @PostMapping("/sync")
    @Transactional
    @Operation(summary = "Collect the state of background jobs; issue the certificate when everything is erased")
    public OffboardingView sync(@PathVariable UUID tenantId) {
        return OffboardingView.of(service.sync(tenantId));
    }

    @GetMapping("/export/link")
    @Operation(summary = "Short-lived download link of the export archive")
    public OffboardingView.Link exportLink(@PathVariable UUID tenantId) {
        var link = service.exportLink(tenantId);
        return new OffboardingView.Link(link.url(), link.expiresAt());
    }

    @PostMapping("/purge")
    @Operation(summary = "Confirm (second factor + client name) and run the erasure, or resume it")
    public OffboardingView purge(@PathVariable UUID tenantId, @RequestBody OffboardingView.PurgeRequest body) {
        return OffboardingView.of(service.startPurge(tenantId, body == null ? null : body.tenantName()));
    }

    @GetMapping(value = "/certificate", produces = MediaType.APPLICATION_PDF_VALUE)
    @Transactional(readOnly = true)
    @Operation(summary = "Download the signed erasure certificate")
    public ResponseEntity<byte[]> certificate(@PathVariable UUID tenantId) {
        ErasureCertificate certificate = service.certificate(tenantId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("certificat-effacement-" + tenantId + ".pdf").build().toString())
                .header("X-Certificate-Sha256", certificate.sha256())
                .body(certificate.pdf());
    }
}
