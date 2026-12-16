package com.openlab.qualitos.quality.offboarding.web;

import com.openlab.qualitos.quality.common.StepUpGuard;
import com.openlab.qualitos.quality.offboarding.application.OffboardingService;
import com.openlab.qualitos.quality.offboarding.domain.OffboardingJob;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.UUID;

/**
 * Surface <b>plateforme</b> de la fin de contrat d'un client désigné par le
 * chemin (ADR 0163), appelée par api-core avec le jeton de l'éditeur. Même
 * verrou que {@code PlatformModuleActivationController} : {@code SUPER_ADMIN}
 * ici et par la règle d'URL {@code /api/v1/platform/**} de
 * {@code SecurityConfig}.
 *
 * <p>Aucune transaction ouverte ici, par exception à §18.3 règle 5 : export et
 * effacement s'exécutent en tâche de fond, chacun dans ses propres
 * transactions, et la requête rend la main avant eux.
 */
@RestController
@RequestMapping("/api/v1/platform/offboarding/{tenantId}")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Platform Offboarding", description = "End of contract of a designated client — Super Admin only")
public class PlatformOffboardingController {

    private final OffboardingService service;
    private final StepUpGuard stepUp;

    public PlatformOffboardingController(OffboardingService service, StepUpGuard stepUp) {
        this.service = service;
        this.stepUp = stepUp;
    }

    @PostMapping(value = "/export", consumes = "application/zip")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Start building the export archive (body: api-core part as a ZIP)")
    public OffboardingWebDto.Job startExport(@PathVariable UUID tenantId, HttpServletRequest request)
            throws IOException {
        // L'archive porte toutes les données du client : même exigence que l'effacement.
        stepUp.require("exporter les données d'un client");
        return OffboardingWebDto.Job.of(service.startExport(tenantId, request.getInputStream()));
    }

    @GetMapping("/export")
    @Operation(summary = "State of the latest export of the client")
    public ResponseEntity<OffboardingWebDto.Job> export(@PathVariable UUID tenantId) {
        return service.latest(tenantId, OffboardingJob.Kind.EXPORT).map(OffboardingWebDto.Job::of)
                .map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/export/link")
    @Operation(summary = "Short-lived download link of the export archive")
    public OffboardingService.ArchiveLinkView exportLink(@PathVariable UUID tenantId) {
        stepUp.require("télécharger l'export d'un client");
        return service.exportLink(tenantId);
    }

    @PostMapping("/purge")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Start erasing the client's data (second factor required)")
    public OffboardingWebDto.Job startPurge(@PathVariable UUID tenantId) {
        stepUp.require("effacer les données d'un client");
        return OffboardingWebDto.Job.of(service.startPurge(tenantId));
    }

    @GetMapping("/purge")
    @Operation(summary = "State of the latest erasure of the client")
    public ResponseEntity<OffboardingWebDto.Job> purge(@PathVariable UUID tenantId) {
        return service.latest(tenantId, OffboardingJob.Kind.PURGE).map(OffboardingWebDto.Job::of)
                .map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/certificate-seal")
    @Operation(summary = "Sign and anchor the SHA-256 of the erasure certificate")
    public OffboardingService.CertificateSeal seal(@PathVariable UUID tenantId,
                                                   @RequestBody OffboardingWebDto.SealRequest body) {
        stepUp.require("sceller un certificat d'effacement");
        return service.sealCertificate(tenantId, body == null ? null : body.sha256());
    }
}
