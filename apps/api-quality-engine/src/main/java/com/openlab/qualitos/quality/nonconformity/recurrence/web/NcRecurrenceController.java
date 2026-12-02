package com.openlab.qualitos.quality.nonconformity.recurrence.web;

import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.authz.web.RequiresPermission;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.RecurrenceService;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.SimilarNcPort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * La liste des ecarts passes a soumettre a relecture, pendant la saisie d'un
 * ecart neuf.
 *
 * <p><b>Pourquoi une lecture a part et non un champ de plus dans la reponse de
 * creation :</b> la question se pose AVANT que l'ecart existe. Le declarant
 * choisit sa categorie, sa nature et son produit, et c'est a ce moment qu'il
 * faut lui montrer ce qui ressemble a ce qu'il decrit -- « pour forcer les gens
 * a les relire avant de finaliser la creation ».
 *
 * <p>Le droit exige est celui de CREER un ecart : c'est pendant cette saisie que
 * la liste se lit, et elle ne montre rien de plus que ce qu'une liste d'ecarts
 * montre deja.
 */
@RestController
@RequestMapping("/api/v1/nc/recurrence")
public class NcRecurrenceController {

    private final RecurrenceService service;

    public NcRecurrenceController(RecurrenceService service) {
        this.service = service;
    }

    @GetMapping("/similar")
    @RequiresPermission(Permission.NC_CREATE)
    @Transactional(readOnly = true)
    public List<SimilarNcDto> similar(@RequestParam(required = false) String category,
                                      @RequestParam(required = false) String subcategoryCode,
                                      @RequestParam(required = false) UUID productId,
                                      @RequestParam(required = false) UUID excludeNcId) {
        return service.findSimilar(category, subcategoryCode, productId, excludeNcId)
                .stream()
                .map(SimilarNcDto::of)
                .toList();
    }

    /**
     * Un ecart passe, tel que la liste le montre.
     *
     * <p>DTO web distinct de celui de l'application (CLAUDE.md §18.3 #6) : ce
     * que l'ecran affiche n'a pas de raison de suivre ce que le port rend.
     */
    public record SimilarNcDto(UUID id, String reference, String title, String severity,
                               String productLabel) {

        static SimilarNcDto of(SimilarNcPort.SimilarNc nc) {
            return new SimilarNcDto(nc.id(), nc.reference(), nc.title(), nc.severity(),
                    nc.productLabel());
        }
    }
}
