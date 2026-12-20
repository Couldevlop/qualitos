package com.openlab.qualitos.quality.storyboard.web;

import com.openlab.qualitos.quality.storyboard.application.StoryboardPrefillService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code POST /api/v1/ai/storyboard/prefill} : les lignes d'un storyboard,
 * préremplies depuis les KPI choisis, pour un mois « MM/AAAA ».
 *
 * <p>Aucun appel à l'IA : c'est une lecture. POST parce que la liste des KPI
 * voyage dans le corps (jusqu'à cinquante identifiants).
 *
 * <p>Mêmes rôles que la génération du récit : le préremplissage ne sert qu'à elle.
 * La lecture des KPI est ouverte à tout authentifié, elle ne restreint donc rien
 * de plus. Le client vient du jeton.
 */
@RestController
@RequestMapping("/api/v1/ai/storyboard")
public class StoryboardPrefillController {

    private final StoryboardPrefillService service;

    public StoryboardPrefillController(StoryboardPrefillService service) {
        this.service = service;
    }

    @PostMapping("/prefill")
    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('QUALITY_MANAGER','DIRECTOR_QUALITY','AUDITOR','ADMIN_TENANT','SUPER_ADMIN','ADMIN')")
    public StoryboardPrefillWebDto.PrefillResponse prefill(
            @Valid @RequestBody StoryboardPrefillWebDto.PrefillRequest request) {
        return StoryboardPrefillWebDto.PrefillResponse.of(service.prefill(request.period(), request.kpiIds()));
    }
}
