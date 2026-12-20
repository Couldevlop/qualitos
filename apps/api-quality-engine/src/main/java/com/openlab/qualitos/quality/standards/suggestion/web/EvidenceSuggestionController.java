package com.openlab.qualitos.quality.standards.suggestion.web;

import com.openlab.qualitos.quality.standards.suggestion.application.EvidenceAnalysisService;
import com.openlab.qualitos.quality.standards.suggestion.application.EvidenceSuggestionService;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionDto;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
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
 * <p>L'analyse se mène en arrière-plan : la demande rend tout de suite l'analyse
 * (202), que l'écran relit jusqu'à ce qu'elle aboutisse. Mesuré en préproduction,
 * le modèle local répond en 51 à 182 s, et l'ingress coupe à 60 s. Le lancement
 * n'ouvre PAS de transaction : la ligne de l'analyse doit être validée avant que
 * le fil de fond ne la relise.
 */
@RestController
@RequestMapping("/api/v1/standards/evidence-suggestions")
@Validated
@PreAuthorize("isAuthenticated()")
public class EvidenceSuggestionController {

    static final String DECIDE_ROLES =
            "hasAnyRole('QUALITY_MANAGER','DIRECTOR_QUALITY','ADMIN_TENANT','SUPER_ADMIN')";

    private final EvidenceSuggestionService service;
    private final EvidenceAnalysisService analyses;

    public EvidenceSuggestionController(EvidenceSuggestionService service, EvidenceAnalysisService analyses) {
        this.service = service;
        this.analyses = analyses;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public SuggestionDto.Overview overview(@RequestParam(required = false) String targetStandard) {
        return service.overview(targetStandard);
    }

    /** L'espace d'une norme : suggestions nées de ses preuves, et conformité prouvée / suggérée. */
    @GetMapping("/adoptions/{adoptionId}")
    @Transactional(readOnly = true)
    public SuggestionDto.AdoptionSuggestions forAdoption(@PathVariable UUID adoptionId) {
        return service.forAdoption(adoptionId);
    }

    /** « Prouvé » et « suggéré en attente » de chaque norme adoptée. */
    @GetMapping("/compliance")
    @Transactional(readOnly = true)
    public List<SuggestionDto.AdoptionCompliance> compliance() {
        return service.complianceByAdoption();
    }

    @PostMapping("/analyze")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public SuggestionDto.AnalysisView analyze(@Valid @RequestBody EvidenceSuggestionWebDto.AnalyzeBody body) {
        return analyses.start(body.adoptionId(), body.evidenceId());
    }

    @GetMapping("/analyses/{id}")
    @Transactional
    public SuggestionDto.AnalysisView analysis(@PathVariable UUID id) {
        return analyses.get(id);
    }

    /** Les analyses encore en cours des preuves d'une adoption. */
    @GetMapping("/analyses")
    @Transactional
    public List<SuggestionDto.AnalysisView> runningAnalyses(@RequestParam UUID adoptionId) {
        return analyses.running(adoptionId);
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
