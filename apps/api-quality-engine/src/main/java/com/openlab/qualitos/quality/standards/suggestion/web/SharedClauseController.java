package com.openlab.qualitos.quality.standards.suggestion.web;

import com.openlab.qualitos.quality.standards.suggestion.application.SharedClauseService;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClauseService.SharedClause;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClauseService.SharedClauses;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClauseService.Target;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Les normes adoptées qui partagent une clause, et la pose d'une pièce sur celles que la
 * personne a choisies (ADR 0183). Le client et l'acteur viennent du jeton.
 *
 * <p>La comparaison par l'IA n'ouvre PAS de transaction : elle tiendrait une connexion
 * pendant tout l'appel. La pose en ouvre une : toutes les normes choisies, ou aucune.
 */
@RestController
@RequestMapping("/api/v1/standards/shared-clauses")
@Validated
@PreAuthorize("isAuthenticated()")
public class SharedClauseController {

    static final int MAX_NOTE = 2_000;
    static final int MAX_TARGETS = 100;

    public record CompareBody(@NotNull UUID adoptionId, @NotNull UUID requirementId,
                              @NotEmpty @Size(max = SharedClauseService.MAX_COMPARED)
                              List<@NotNull UUID> otherAdoptionIds) {
    }

    public record TargetBody(@NotNull UUID adoptionId,
                             @NotEmpty @Size(max = MAX_TARGETS) List<@NotNull UUID> requirementIds) {
    }

    public record LinkBody(@NotNull UUID documentId, @Size(max = MAX_NOTE) String note,
                           @NotEmpty @Size(max = MAX_TARGETS) List<@NotNull @Valid TargetBody> targets) {
    }

    public record Linked(int created) {
    }

    private final SharedClauseService service;

    public SharedClauseController(SharedClauseService service) {
        this.service = service;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public SharedClauses find(@RequestParam UUID adoptionId, @RequestParam UUID requirementId) {
        return service.find(adoptionId, requirementId);
    }

    @PostMapping("/compare")
    public List<SharedClause> compare(@Valid @RequestBody CompareBody body) {
        return service.compare(body.adoptionId(), body.requirementId(), body.otherAdoptionIds());
    }

    @PostMapping("/evidence")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Linked link(@Valid @RequestBody LinkBody body) {
        return new Linked(service.link(body.documentId(), body.note(), body.targets().stream()
                .map(t -> new Target(t.adoptionId(), t.requirementIds())).toList()));
    }
}
