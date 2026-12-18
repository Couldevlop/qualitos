package com.openlab.qualitos.quality.docs.sealed.web;

import com.openlab.qualitos.quality.docs.sealed.application.SealedApprovalService;
import com.openlab.qualitos.quality.docs.sealed.application.SealedApprovalView;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * La LECTURE des preuves d'approbation scellée d'un document, pour la vue des
 * versions de la GED. Même droit de lecture que le document lui-même. Il n'y a pas
 * d'écriture ici : l'acceptation d'une approbation scellée n'est ouverte qu'en
 * processus, au module qui l'a scellée (ADR 0168).
 */
@RestController
public class SealedApprovalController {

    private final SealedApprovalService service;

    public SealedApprovalController(SealedApprovalService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/documents/{id}/sealed-approvals")
    @Transactional(readOnly = true)
    public List<SealedApprovalView> list(@PathVariable UUID id) {
        return service.list(id);
    }
}
