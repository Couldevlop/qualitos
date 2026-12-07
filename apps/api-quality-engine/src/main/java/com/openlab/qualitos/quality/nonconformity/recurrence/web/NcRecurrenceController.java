package com.openlab.qualitos.quality.nonconformity.recurrence.web;

import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceDto;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Les écarts antérieurs qu'on propose de relire avant d'en créer un nouveau.
 *
 * <p>{@code @Transactional} se pose ici, au contrôleur (§18.3 #5).
 *
 * <p>Lecture seule, et ouverte à qui peut déclarer un écart : refuser ces
 * lignes à celui qui saisit reviendrait à lui demander de reconnaître une
 * récidive sans lui montrer les candidates.
 */
@RestController
// Sous le chemin des ecarts, et non a cote : ces deux lectures portent sur
// des non-conformites, et tout ce qui les expose vit sous /api/v1/nc --
// routage d'entree, convention de version et regles de la chaine de
// securite comprises. Un chemin hors convention se serait fait oublier au
// premier reglage d'ingress.
@RequestMapping("/api/v1/nc/recurrence")
public class NcRecurrenceController {

    /*
     * AUCUNE annotation de role sur ces deux lectures, et c'est la meme regle
     * que sur la fiche : la lecture des ecarts n'est pas gardee par une LISTE DE
     * ROLES EN DUR -- une telle liste double le catalogue de droits parametrable
     * par client (§18.2 #9) et derive des qu'un client y ajoute un role. Ce qui
     * garde ces points, c'est la PORTEE PAR ENREGISTREMENT (ADR 0081), portee
     * jusqu'a la requete par ReaderScope : sans « voir toutes les NC », le
     * lecteur ne se voit proposer que les ecarts qu'il a declares, et la fenetre
     * de relecture d'un autre ecart lui est introuvable.
     */

    private final NcRecurrenceService service;

    public NcRecurrenceController(NcRecurrenceService service) {
        this.service = service;
    }

    @GetMapping("/similar")
    @Transactional(readOnly = true)
    public List<NcRecurrenceDto.SimilarRow> similar(@RequestParam String category,
                                                    @RequestParam String nature,
                                                    @RequestParam UUID productId,
                                                    @RequestParam(required = false) UUID excluded) {
        return service.findSimilar(category, nature, productId, excluded);
    }

    @GetMapping("/{ncId}/summary")
    @Transactional(readOnly = true)
    public NcRecurrenceDto.Summary summary(@PathVariable UUID ncId) {
        return service.summary(ncId);
    }
}
