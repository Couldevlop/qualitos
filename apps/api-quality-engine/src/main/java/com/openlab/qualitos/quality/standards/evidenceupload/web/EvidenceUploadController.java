package com.openlab.qualitos.quality.standards.evidenceupload.web;

import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.authz.web.RequiresPermission;
import com.openlab.qualitos.quality.standards.EvidenceType;
import com.openlab.qualitos.quality.standards.evidenceupload.application.EvidenceUploadService;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

/**
 * Charger une preuve depuis l'espace d'une norme : le fichier entre dans la GED, puis
 * il est lié comme preuve à l'exigence, en une seule transaction.
 *
 * <p>Sous le préfixe {@code /api/v1/document-files}, et non sous
 * {@code /api/v1/standards} : c'est le seul préfixe auquel le proxy accorde une taille
 * de corps de 52 Mo et sur lequel le pare-feu ne lit pas le corps d'un fichier binaire
 * (ingress {@code qualitos-document-files}). Ailleurs, la limite est de 12 Mo, sous le
 * plafond de 50 Mo de la GED. La borne qui fait foi reste celle de la GED, par client.
 *
 * <p>Déposer dans la GED demande le droit d'y écrire : {@code DOCUMENT_EDIT}, comme le
 * dépôt d'un fichier de version. Le client et l'acteur viennent du jeton.
 */
@RestController
@RequestMapping("/api/v1/document-files/standards-evidence")
@Validated
public class EvidenceUploadController {

    /** Une note de preuve reste une note : au-delà, c'est un document à déposer. */
    static final int MAX_NOTE = 2_000;

    private final EvidenceUploadService service;

    public EvidenceUploadController(EvidenceUploadService service) {
        this.service = service;
    }

    @PostMapping(value = "/{adoptionId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission(Permission.DOCUMENT_EDIT)
    @Transactional
    public EvidenceUploadService.UploadedEvidence upload(@PathVariable UUID adoptionId,
                                                         @RequestParam UUID requirementId,
                                                         @RequestParam(defaultValue = "DOCUMENT")
                                                         EvidenceType evidenceType,
                                                         @RequestParam(required = false)
                                                         @Size(max = MAX_NOTE) String note,
                                                         @RequestParam("file") MultipartFile file) throws IOException {
        return service.upload(new EvidenceUploadService.UploadCommand(adoptionId, requirementId, evidenceType,
                note, file.getOriginalFilename(), file.getContentType(), file.getBytes()));
    }
}
