package com.openlab.qualitos.core.partnerbranding.web;

import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.ConsentView;
import com.openlab.qualitos.core.partnerbranding.application.ReportCoBrandingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Le client accepte, accord par accord, que les rapports établis chez lui par
 * un cabinet portent la marque de ce cabinet (ADR 0160).
 *
 * <p>Même garde que l'accord lui-même : l'administrateur du client. Le client
 * vient du jeton ; un accord d'un autre client répond « introuvable ».
 */
@RestController
@RequestMapping("/api/v1/partner-access")
@PreAuthorize("hasAnyRole('ADMIN', 'ADMIN_TENANT')")
@Tag(name = "Partner access", description = "Accès des cabinets — décision du client")
public class ReportCoBrandingConsentController {

    private static final Logger log = LoggerFactory.getLogger(ReportCoBrandingConsentController.class);

    private final ReportCoBrandingService service;

    public ReportCoBrandingConsentController(ReportCoBrandingService service) {
        this.service = service;
    }

    @GetMapping("/report-branding")
    @Transactional(readOnly = true)
    @Operation(summary = "What the client decided, per engagement, about the firm's brand on its reports")
    public ResponseEntity<List<ConsentView>> list() {
        return ResponseEntity.ok(service.consents());
    }

    @PutMapping("/{engagementId}/report-branding")
    @Transactional
    @Operation(summary = "Allow or withdraw the firm's brand on the reports made under this engagement")
    public ResponseEntity<ConsentView> decide(@PathVariable UUID engagementId,
                                              @RequestBody ConsentRequest request) {
        ConsentView saved = service.decide(engagementId, request != null && request.allowed());
        log.info("partner.engagement.report_branding engagement_id={} allowed={} actor={}",
                engagementId, saved.allowed(), saved.decidedBy());
        return ResponseEntity.ok(saved);
    }

    public record ConsentRequest(boolean allowed) {
    }
}
