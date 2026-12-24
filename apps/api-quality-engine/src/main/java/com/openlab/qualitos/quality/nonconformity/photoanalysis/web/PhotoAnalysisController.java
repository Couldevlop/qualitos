package com.openlab.qualitos.quality.nonconformity.photoanalysis.web;

import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.authz.web.RequiresPermission;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisService;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisView;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Les défauts que l'IA dit voir sur les photos d'un écart. Le lancement n'ouvre PAS de
 * transaction : la ligne doit être validée avant que le fil de fond ne la relise.
 */
@RestController
@RequestMapping("/api/v1/nc/{ncId}/photos")
public class PhotoAnalysisController {

    private final PhotoAnalysisService service;

    public PhotoAnalysisController(PhotoAnalysisService service) {
        this.service = service;
    }

    /** Qui peut joindre une photo peut la faire analyser. */
    @PostMapping("/{photoId}/defect-analysis")
    @RequiresPermission(Permission.NC_PHOTO)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public PhotoAnalysisView start(@PathVariable UUID ncId, @PathVariable UUID photoId) {
        return service.start(ncId, photoId);
    }

    @GetMapping("/defect-analyses")
    @Transactional
    public List<PhotoAnalysisView> latest(@PathVariable UUID ncId) {
        return service.latest(ncId);
    }
}
