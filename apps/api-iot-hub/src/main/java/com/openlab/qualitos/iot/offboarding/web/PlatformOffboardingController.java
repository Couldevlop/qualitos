package com.openlab.qualitos.iot.offboarding.web;

import com.openlab.qualitos.iot.offboarding.application.IotOffboardingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.util.UUID;

/**
 * Surface <b>plateforme</b> de fin de contrat : l'éditeur exporte puis efface
 * les données IoT d'un client désigné par le CHEMIN (ADR 0163).
 *
 * <p>Ce n'est pas une entorse à §18.2 règle 2 : la règle empêche un utilisateur
 * de forger son appartenance ; ici l'acteur est l'éditeur, sur une surface
 * réservée au seul {@code SUPER_ADMIN} — verrouillée deux fois, par ce
 * {@code @PreAuthorize} de classe et par une règle d'URL dans
 * {@code SecurityConfig}. C'est le parti du moteur qualité pour l'activation
 * des modules d'un client désigné.
 *
 * <p>Export et purge exigent en outre un second facteur ({@link StepUpGuard}),
 * comme au moteur qualité : le hub ne se fie pas au seul contrôle d'api-core.
 *
 * <p>Pas de {@code @Transactional} ici : l'export tient sa propre transaction
 * en lecture pendant l'écriture du flux, et la purge en tient une pour
 * l'effacement, suivie d'un recalcul qui ne peut pas tourner en transaction.
 */
@RestController
@RequestMapping("/api/v1/platform/offboarding/{tenantId}")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Platform offboarding", description = "End of contract for a designated client — Super Admin only")
public class PlatformOffboardingController {

    static final MediaType ZIP = MediaType.parseMediaType("application/zip");

    private final IotOffboardingService service;
    private final StepUpGuard stepUp;

    public PlatformOffboardingController(IotOffboardingService service, StepUpGuard stepUp) {
        this.service = service;
        this.stepUp = stepUp;
    }

    @GetMapping(value = "/export", produces = "application/zip")
    @Operation(summary = "Stream the IoT data of a designated client as a ZIP of JSON tables")
    public ResponseEntity<StreamingResponseBody> export(@PathVariable UUID tenantId) {
        // Avant le flux : une fois la réponse engagée, un refus ne serait plus un 403.
        stepUp.require("exporter les données d'un client");
        StreamingResponseBody body = out -> service.export(tenantId, out);
        return ResponseEntity.ok()
                .contentType(ZIP)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"iot-hub-" + tenantId + ".zip\"")
                .body(body);
    }

    @PostMapping("/purge")
    @Operation(summary = "Erase the IoT data of a designated client (idempotent)")
    public PurgeResponse purge(@PathVariable UUID tenantId) {
        stepUp.require("effacer les données d'un client");
        return PurgeResponse.of(service.purge(tenantId));
    }
}
