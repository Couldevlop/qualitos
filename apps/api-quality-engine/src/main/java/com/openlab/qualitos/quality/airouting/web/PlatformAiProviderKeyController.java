package com.openlab.qualitos.quality.airouting.web;

import com.openlab.qualitos.quality.airouting.application.AiProviderKeyAdminService;
import com.openlab.qualitos.quality.airouting.application.AiProviderKeyDto;
import com.openlab.qualitos.quality.common.StepUpGuard;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Les clés de la <b>plateforme</b> (ADR 0169) : une par fournisseur externe, au
 * service des clients qui n'ont pas saisi la leur.
 *
 * <p>Réservée au seul {@code SUPER_ADMIN}, verrouillée deux fois : par ce
 * {@code @PreAuthorize} et par la règle d'URL {@code /api/v1/platform/**} de
 * {@code SecurityConfig}. Un administrateur de client qui l'atteindrait choisirait
 * la clé, donc le compte, sous lequel partent les demandes de tous les autres.
 * Poser ou retirer une clé exige le second facteur.
 */
@RestController
@RequestMapping("/api/v1/platform/ai/provider-keys")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Platform AI provider keys", description = "Platform-wide LLM provider API keys — Super Admin only")
public class PlatformAiProviderKeyController {

    private final AiProviderKeyAdminService service;
    private final StepUpGuard stepUp;

    public PlatformAiProviderKeyController(AiProviderKeyAdminService service, StepUpGuard stepUp) {
        this.service = service;
        this.stepUp = stepUp;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Which providers have a platform key (never the key itself)")
    public AiProviderKeyDto.Listing list() {
        return service.listPlatform();
    }

    @PutMapping("/{provider}")
    @Transactional
    @Operation(summary = "Store or replace the platform key for a provider (second factor required)")
    public AiProviderKeyDto.Listing set(@PathVariable String provider,
                                        @Valid @RequestBody AiProviderKeyWebDto request) {
        stepUp.require("enregistrer une clé de fournisseur d'IA de la plateforme");
        return service.setPlatform(new AiProviderKeyDto.SetCommand(provider, request.apiKey()));
    }

    @DeleteMapping("/{provider}")
    @Transactional
    @Operation(summary = "Remove the platform key for a provider (second factor required)")
    public AiProviderKeyDto.Listing remove(@PathVariable String provider) {
        stepUp.require("retirer une clé de fournisseur d'IA de la plateforme");
        return service.removePlatform(provider);
    }
}
