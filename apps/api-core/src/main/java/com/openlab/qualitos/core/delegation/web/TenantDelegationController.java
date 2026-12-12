package com.openlab.qualitos.core.delegation.web;

import com.openlab.qualitos.core.common.CurrentUser;
import com.openlab.qualitos.core.common.MissingTenantContextException;
import com.openlab.qualitos.core.delegation.application.DelegationService;
import com.openlab.qualitos.core.delegation.application.DelegationViews.SessionView;
import com.openlab.qualitos.core.security.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * L'administrateur du client voit qui est entré chez lui, et reprend une
 * session quand il veut (ADR 0158 §3).
 *
 * <p>Le client vient du jeton ; une session d'un autre client est introuvable.
 */
@RestController
@RequestMapping("/api/v1/partner-access/sessions")
@PreAuthorize("hasAnyRole('ADMIN', 'ADMIN_TENANT')")
@Tag(name = "Delegated sessions (customer)", description = "Qui est entré chez le client, et la reprise")
public class TenantDelegationController {

    private final DelegationService service;

    public TenantDelegationController(DelegationService service) {
        this.service = service;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "The delegated sessions opened in this tenant")
    public ResponseEntity<List<SessionView>> list() {
        return ResponseEntity.ok(service.sessionsOf(currentTenant()));
    }

    @PostMapping("/{sessionId}/revoke")
    @Transactional
    @Operation(summary = "Take back a delegated session, at once")
    public ResponseEntity<SessionView> revoke(@PathVariable UUID sessionId) {
        return ResponseEntity.ok(service.revoke(currentTenant(), sessionId,
                CurrentUser.userId().orElse(null)));
    }

    private static UUID currentTenant() {
        String raw = TenantContext.getTenantId();
        if (raw == null || raw.isBlank()) {
            throw new MissingTenantContextException();
        }
        return UUID.fromString(raw);
    }
}
