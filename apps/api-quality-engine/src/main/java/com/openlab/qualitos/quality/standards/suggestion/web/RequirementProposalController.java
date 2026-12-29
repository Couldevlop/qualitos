package com.openlab.qualitos.quality.standards.suggestion.web;

import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.authz.web.RequiresPermission;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

/**
 * Les exigences de la norme ouverte les plus proches d'un document à déposer (ADR 0181).
 *
 * <p>Ces appels ne changent rien et n'ouvrent PAS de transaction : l'appel à l'IA dure, et
 * tiendrait une connexion pour rien. Chaque lecture ouvre la sienne.
 *
 * <p>Le fichier passe par {@code /api/v1/document-files}, seul préfixe auquel le proxy
 * accorde la taille des fichiers de la GED, et demande le même droit que son dépôt.
 */
@RestController
@Validated
@PreAuthorize("isAuthenticated()")
public class RequirementProposalController {

    private final RequirementProposalService service;

    public RequirementProposalController(RequirementProposalService service) {
        this.service = service;
    }

    @PostMapping("/api/v1/standards/requirement-proposals")
    public RequirementProposalService.Proposal forDocument(
            @Valid @RequestBody EvidenceSuggestionWebDto.ProposalBody body) {
        return service.forDocument(body.adoptionId(), body.documentId());
    }

    @PostMapping(value = "/api/v1/document-files/standards-evidence/{adoptionId}/requirement-proposals",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission(Permission.DOCUMENT_EDIT)
    public RequirementProposalService.Proposal forFile(@PathVariable UUID adoptionId,
                                                       @RequestParam("file") MultipartFile file) throws IOException {
        return service.forFile(adoptionId, file.getOriginalFilename(), file.getContentType(), file.getBytes());
    }
}
