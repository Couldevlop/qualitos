package com.openlab.qualitos.core.partnerbranding.web;

import com.openlab.qualitos.core.common.CurrentUser;
import com.openlab.qualitos.core.delegation.web.DelegationHeaders;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.ReportBrandingView;
import com.openlab.qualitos.core.partnerbranding.application.ReportCoBrandingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ce que le moteur demande avant d'imprimer un rapport en session déléguée :
 * porte-t-il la marque d'un cabinet, et laquelle ? (ADR 0160)
 *
 * <p>Sous {@code /api/v1/delegation/}, comme l'introspection : le filtre des
 * requêtes déléguées laisse passer ce préfixe tel quel, et ce contrôleur rejoue
 * lui-même la session à partir des DEUX jetons propagés. Le cabinet, le client
 * et l'accord viennent de cette session revérifiée — aucun paramètre ne les
 * désigne, si bien qu'un cabinet ne peut pas obtenir sa marque chez un client
 * qui ne l'a pas accordée, ni la marque d'un autre cabinet.
 *
 * <p>Ce chemin n'est pas routé par l'entrée publique : seul le moteur l'appelle.
 */
@RestController
@Tag(name = "Delegation introspection", description = "Le moteur vérifie une requête déléguée")
public class DelegatedReportBrandingController {

    private final ReportCoBrandingService service;

    public DelegatedReportBrandingController(ReportCoBrandingService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/delegation/report-branding")
    @Transactional(readOnly = true)
    @Operation(summary = "The firm brand a report produced in this delegated session must carry, if any")
    public ResponseEntity<ReportBrandingView> reportBranding(
            @RequestHeader(name = DelegationHeaders.DELEGATION, required = false) String token) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(service.forDelegatedReport(CurrentUser.userId().orElse(null), token));
    }
}
