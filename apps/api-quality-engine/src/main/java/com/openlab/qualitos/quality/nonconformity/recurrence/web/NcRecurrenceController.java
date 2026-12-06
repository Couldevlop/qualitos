package com.openlab.qualitos.quality.nonconformity.recurrence.web;

import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceDto;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceService;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping("/api/nc/recurrence")
public class NcRecurrenceController {

    private final NcRecurrenceService service;

    public NcRecurrenceController(NcRecurrenceService service) {
        this.service = service;
    }

    @GetMapping("/similar")
    @PreAuthorize("hasAnyRole('ADMIN_TENANT','QUALITY_DIRECTOR','QUALITY_MANAGER','AUDITOR','USER')")
    @Transactional(readOnly = true)
    public List<NcRecurrenceDto.SimilarRow> similar(@RequestParam String category,
                                                    @RequestParam String nature,
                                                    @RequestParam UUID productId,
                                                    @RequestParam(required = false) UUID excluded) {
        return service.findSimilar(category, nature, productId, excluded);
    }

    @GetMapping("/{ncId}/summary")
    @PreAuthorize("hasAnyRole('ADMIN_TENANT','QUALITY_DIRECTOR','QUALITY_MANAGER','AUDITOR','USER')")
    @Transactional(readOnly = true)
    public NcRecurrenceDto.Summary summary(@PathVariable UUID ncId) {
        return service.summary(ncId);
    }
}
