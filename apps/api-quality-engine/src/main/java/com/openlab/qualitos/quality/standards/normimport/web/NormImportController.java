package com.openlab.qualitos.quality.standards.normimport.web;

import com.openlab.qualitos.quality.standards.StandardsController;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * Importer une norme propre au client (ADR 0182), une par requête.
 *
 * <p>Ajouter une norme est un paramétrage : seul l'administrateur du client le fait, comme
 * l'adoption. Le client et l'acteur viennent du jeton.
 *
 * <p>Le fichier passe par {@code /api/v1/document-files} : ailleurs, le pare-feu lirait le
 * corps et prendrait le texte d'une norme pour une attaque.
 */
@RestController
@PreAuthorize(StandardsController.TENANT_ADMIN)
public class NormImportController {

    static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final NormImportService service;

    public NormImportController(NormImportService service) {
        this.service = service;
    }

    @GetMapping(value = "/api/v1/standards/imports/template.xlsx", produces = XLSX)
    public ResponseEntity<byte[]> template() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("modele-import-norme.xlsx").build().toString())
                .contentType(MediaType.parseMediaType(XLSX))
                .body(service.template());
    }

    /** Lit le classeur et rend ce qui serait importé, avec ses défauts. Rien n'est enregistré. */
    @PostMapping(value = "/api/v1/document-files/standards-imports/preview",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public NormImportService.Preview preview(@RequestParam("file") MultipartFile file) throws IOException {
        return service.preview(file.getBytes());
    }

    @PostMapping(value = "/api/v1/document-files/standards-imports", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public NormImportService.Imported importNorm(@RequestParam("file") MultipartFile file,
                                                 @RequestParam(defaultValue = "false") boolean rightsConfirmed,
                                                 @RequestParam(defaultValue = "false") boolean aiTextAllowed)
            throws IOException {
        return service.importNorm(file.getBytes(), rightsConfirmed, aiTextAllowed);
    }
}
