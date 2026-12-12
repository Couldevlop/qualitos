package com.openlab.qualitos.core.delegation.web;

import com.openlab.qualitos.core.common.CurrentUser;
import com.openlab.qualitos.core.delegation.application.DelegationService;
import com.openlab.qualitos.core.delegation.application.DelegationViews.Introspection;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ce que le moteur qualité demande à chaque requête déléguée (ADR 0158 §4).
 *
 * <p>Le moteur propage les DEUX jetons de la requête qu'il sert : le jeton
 * Keycloak (qui agit) et le jeton de délégation (chez qui). Ce service rejoue
 * tout, sans cache, et répond « actif » ou « inactif, parce que ». Un refus
 * n'est pas une erreur HTTP : c'est une réponse, que le moteur consigne.
 *
 * <p>Ce chemin n'est pas routé par l'entrée publique : seul le moteur
 * l'appelle, sur l'adresse interne d'{@code api-core}.
 */
@RestController
@RequestMapping("/api/v1/delegation")
@Tag(name = "Delegation introspection", description = "Le moteur vérifie une requête déléguée")
public class DelegationIntrospectionController {

    private final DelegationService service;

    public DelegationIntrospectionController(DelegationService service) {
        this.service = service;
    }

    @GetMapping("/introspect")
    @Transactional(readOnly = true)
    @Operation(summary = "Check a delegated request again: session, engagement and scope")
    public ResponseEntity<Introspection> introspect(
            @RequestHeader(name = DelegationHeaders.DELEGATION, required = false) String token,
            @RequestParam(name = "write", defaultValue = "false") boolean write) {
        return ResponseEntity.ok(service.introspect(CurrentUser.userId().orElse(null), token, write));
    }
}
