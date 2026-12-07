package com.openlab.qualitos.quality.capa.recurrencemeasure.web;

import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureDto;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * LA MESURE PAR RÉCIDIVE.
 *
 * <p>Aucune annotation de rôle : le droit de juger l'efficacité est porté par
 * le service qui écrit le verdict (ADR 0144) — la personne désignée sur le
 * dossier le porte sans détenir le droit général, et nul autre ne le peut. Le
 * redoubler ici refuserait à celui-là même à qui la vérification a été confiée.
 */
@RestController
@RequestMapping("/api/v1/capa/recurrence-measure")
public class RecurrenceMeasureController {

    private final RecurrenceMeasureService service;

    public RecurrenceMeasureController(RecurrenceMeasureService service) {
        this.service = service;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public RecurrenceMeasureDto.Summary measure() {
        return service.measure();
    }

    @PostMapping("/{capaId}/confirm")
    @Transactional
    public ResponseEntity<Void> confirm(@PathVariable UUID capaId,
                                        @Valid @RequestBody
                                        RecurrenceMeasureDtoWeb.ConfirmRequest request) {
        service.confirm(capaId, request.effective(), request.observed());
        return ResponseEntity.noContent().build();
    }
}
