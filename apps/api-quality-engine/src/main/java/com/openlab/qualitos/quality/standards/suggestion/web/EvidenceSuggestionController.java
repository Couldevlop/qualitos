package com.openlab.qualitos.quality.standards.suggestion.web;

import com.openlab.qualitos.quality.standards.suggestion.application.EvidenceSuggestionService;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionDto;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Suggestions de rattachement de preuves entre normes (Standards Hub, ADR 0165).
 *
 * <p>Lire et lancer l'analyse d'une preuve sont ouverts à tout utilisateur
 * authentifié, comme le rattachement d'une preuve dont l'analyse est la suite.
 * Décider — accepter, accepter comme partielle, refuser — revient aux rôles
 * qui pilotent le système qualité : c'est la décision qui fait entrer une
 * preuve dans le calcul de conformité. Client et acteur viennent du jeton.
 *
 * <p>L'analyse n'ouvre PAS de transaction ici : elle attend l'IA, parfois
 * longtemps, et une connexion tenue pendant ce temps manquerait aux autres
 * requêtes. Ses lectures et ses écritures se font chacune dans la leur.
 */
@RestController
@RequestMapping("/api/v1/standards/evidence-suggestions")
@Validated
@PreAuthorize("isAuthenticated()")
public class EvidenceSuggestionController {

    static final String DECIDE_ROLES =
            "hasAnyRole('QUALITY_MANAGER','DIRECTOR_QUALITY','ADMIN_TENANT','SUPER_ADMIN')";

    private final EvidenceSuggestionService service;

    public EvidenceSuggestionController(EvidenceSuggestionService service) {
        this.service = service;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public SuggestionDto.Overview overview(@RequestParam(required = false) String targetStandard) {
        return service.overview(targetStandard);
    }

    @PostMapping("/analyze")
    public SuggestionDto.AnalysisResult analyze(@Valid @RequestBody EvidenceSuggestionWebDto.AnalyzeBody body) {
        return service.analyze(body.adoptionId(), body.evidenceId());
    }

    @PostMapping("/{id}/accept")
    @PreAuthorize(DECIDE_ROLES)
    @Transactional
    public SuggestionDto.SuggestionView accept(@PathVariable UUID id) {
        return service.accept(id);
    }

    @PostMapping("/{id}/accept-partial")
    @PreAuthorize(DECIDE_ROLES)
    @Transactional
    public SuggestionDto.SuggestionView acceptAsPartial(@PathVariable UUID id) {
        return service.acceptAsPartial(id);
    }

    @PostMapping("/{id}/refuse")
    @PreAuthorize(DECIDE_ROLES)
    @Transactional
    public SuggestionDto.SuggestionView refuse(@PathVariable UUID id,
                                               @Valid @RequestBody EvidenceSuggestionWebDto.RefuseBody body) {
        return service.refuse(id, body.reason());
    }
}
