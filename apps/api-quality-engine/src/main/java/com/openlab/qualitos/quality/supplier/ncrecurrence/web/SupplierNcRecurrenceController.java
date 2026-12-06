package com.openlab.qualitos.quality.supplier.ncrecurrence.web;

import com.openlab.qualitos.quality.supplier.ncrecurrence.application.SupplierNcRecurrenceDto;
import com.openlab.qualitos.quality.supplier.ncrecurrence.application.SupplierNcRecurrenceService;
import jakarta.validation.constraints.Size;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Les écarts fournisseur antérieurs de même classement.
 *
 * <p>Sous le chemin du fournisseur, et non à côté : la question « quels écarts
 * antérieurs ressemblent à celui-ci ? » porte sur UN fournisseur, et c'est son
 * chemin qui dit lequel. Le routage d'entrée et les règles de la chaîne de
 * sécurité suivent sans réglage propre.
 *
 * <p>{@code @Transactional} se pose ici (§18.3 #5), en lecture seule.
 *
 * <p>AUCUNE annotation de rôle en dur : la lecture des écarts d'un fournisseur
 * n'en porte pas ailleurs (voir {@code SupplierController.listNc}) — une liste
 * de rôles écrite dans le code doublerait le catalogue de droits paramétrable
 * par client (§18.2 #9).
 */
@RestController
@RequestMapping("/api/v1/suppliers/{supplierId}/non-conformities/recurrence")
@Validated
public class SupplierNcRecurrenceController {

    private final SupplierNcRecurrenceService service;

    public SupplierNcRecurrenceController(SupplierNcRecurrenceService service) {
        this.service = service;
    }

    /**
     * Les candidats, sur les QUATRE champs du classement.
     *
     * <p>Un classement incomplet rend une liste vide, et non une erreur :
     * l'écran interroge à chaque choix, et la question n'a de réponse qu'une
     * fois les quatre champs posés.
     */
    @GetMapping("/similar")
    @Transactional(readOnly = true)
    public List<SupplierNcRecurrenceDto.SimilarRow> similar(
            @PathVariable UUID supplierId,
            @RequestParam(required = false) @Size(max = 32) String category,
            @RequestParam(required = false) @Size(max = 30) String nature,
            @RequestParam(required = false) @Size(max = 100) String partNumber,
            /* L'écart en cours de modification ne se propose pas à lui-même. */
            @RequestParam(required = false) UUID excluded) {
        return service.findSimilar(supplierId, category, nature, partNumber, excluded);
    }

    /** De quels écarts antérieurs cet écart a été déclaré la reprise. */
    @GetMapping("/{ncId}/previous")
    @Transactional(readOnly = true)
    public List<UUID> previous(@PathVariable UUID supplierId, @PathVariable UUID ncId) {
        return service.previousOf(ncId);
    }
}
