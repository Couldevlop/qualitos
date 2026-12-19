package com.openlab.qualitos.quality.airouting.web;

import com.openlab.qualitos.quality.airouting.application.AiProviderKeyAdminService;
import com.openlab.qualitos.quality.airouting.application.AiProviderKeyDto;
import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.authz.web.RequiresPermission;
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
 * Les clés propres du client (« bring your own key », ADR 0169) : quand elle
 * existe, elle remplace pour lui la clé de la plateforme.
 *
 * <p>Paramétrage du client : réservé à son administrateur ({@code authz.manage}),
 * comme le choix du fournisseur (ADR 0102). Le client vient du jeton, jamais du
 * chemin ni du corps (§18.2 n° 2). Poser ou retirer une clé exige le second
 * facteur : c'est elle qui décide sous quel compte, et donc chez qui, partent les
 * données du client.
 */
@RestController
@RequestMapping("/api/v1/ai/provider-keys")
@PreAuthorize("isAuthenticated()")
@RequiresPermission(Permission.AUTHZ_MANAGE)
@Tag(name = "AI provider keys", description = "The tenant's own LLM provider API keys")
public class AiProviderKeyController {

    private final AiProviderKeyAdminService service;
    private final StepUpGuard stepUp;

    public AiProviderKeyController(AiProviderKeyAdminService service, StepUpGuard stepUp) {
        this.service = service;
        this.stepUp = stepUp;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Which providers have a key of the tenant's own (never the key itself)")
    public AiProviderKeyDto.Listing list() {
        return service.listTenant();
    }

    @PutMapping("/{provider}")
    @Transactional
    @Operation(summary = "Store or replace the tenant's key for a provider (second factor required)")
    public AiProviderKeyDto.Listing set(@PathVariable String provider,
                                        @Valid @RequestBody AiProviderKeyWebDto request) {
        stepUp.require("enregistrer une clé de fournisseur d'IA");
        return service.setTenant(new AiProviderKeyDto.SetCommand(provider, request.apiKey()));
    }

    @DeleteMapping("/{provider}")
    @Transactional
    @Operation(summary = "Remove the tenant's key for a provider (second factor required)")
    public AiProviderKeyDto.Listing remove(@PathVariable String provider) {
        stepUp.require("retirer une clé de fournisseur d'IA");
        return service.removeTenant(provider);
    }
}
