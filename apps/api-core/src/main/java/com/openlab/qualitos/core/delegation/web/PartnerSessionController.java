package com.openlab.qualitos.core.delegation.web;

import com.openlab.qualitos.core.common.CurrentUser;
import com.openlab.qualitos.core.delegation.application.DelegationService;
import com.openlab.qualitos.core.delegation.application.DelegationViews.OpenedSession;
import com.openlab.qualitos.core.delegation.application.DelegationViews.SessionView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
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
 * Le consultant ouvre et quitte ses sessions déléguées (ADR 0158).
 *
 * <p>Il désigne un <b>accord</b>, jamais un client : le client est celui de
 * l'accord, relu en base. Rien de ce que la requête porte ne choisit chez qui
 * il entre (§18.2 #2).
 *
 * <p>Sous {@code /api/v1/partner/portfolio}, déjà routé vers {@code api-core}
 * et réservé au rôle {@code CONSULTANT} par {@code SecurityConfig}.
 */
@RestController
@RequestMapping("/api/v1/partner/portfolio")
@PreAuthorize("hasRole('CONSULTANT')")
@Tag(name = "Delegated sessions", description = "Un consultant entre chez un client sur son accord")
public class PartnerSessionController {

    private final DelegationService service;

    public PartnerSessionController(DelegationService service) {
        this.service = service;
    }

    @PostMapping("/{engagementId}/sessions")
    @Transactional
    @Operation(summary = "Open a delegated session on a granted engagement")
    public ResponseEntity<OpenedSession> open(@PathVariable UUID engagementId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.open(CurrentUser.userId().orElse(null), engagementId));
    }

    @GetMapping("/sessions")
    @Transactional(readOnly = true)
    @Operation(summary = "The delegated sessions of this consultant that are still open")
    public ResponseEntity<List<SessionView>> mine() {
        return ResponseEntity.ok(service.liveSessionsOf(CurrentUser.userId().orElse(null)));
    }

    @PostMapping("/sessions/{sessionId}/end")
    @Transactional
    @Operation(summary = "Leave a delegated session")
    public ResponseEntity<SessionView> end(@PathVariable UUID sessionId) {
        return ResponseEntity.ok(service.close(CurrentUser.userId().orElse(null), sessionId));
    }
}
