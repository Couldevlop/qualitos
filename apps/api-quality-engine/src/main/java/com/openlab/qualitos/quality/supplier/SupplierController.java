package com.openlab.qualitos.quality.supplier;

import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.authz.web.RequiresPermission;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Le panel fournisseurs et ses écarts (§4.6).
 *
 * <p>LES ECRITURES PORTENT UN DROIT, les lectures non. Aucune route de ce
 * contrôleur n'en portait : elles tombaient sous le seul
 * {@code .anyRequest().authenticated()}, et n'importe quel compte du client —
 * utilisateur, auditeur de cabinet invité pour la semaine — pouvait radier un
 * fournisseur ou effacer son certificat. La lecture reste ouverte à tout
 * authentifié : consulter le panel et ses scores est le propre d'un acheteur,
 * d'un préparateur comme d'un auditeur.
 */
@RestController
@RequestMapping("/api/v1/suppliers")
public class SupplierController {

    private final SupplierService service;

    private final SupplierRiskPredictionService riskPrediction;

    private final SupplierNcReportService ncReport;

    public SupplierController(SupplierService service,
                              SupplierRiskPredictionService riskPrediction,
                              SupplierNcReportService ncReport) {
        this.service = service;
        this.riskPrediction = riskPrediction;
        this.ncReport = ncReport;
    }

    /**
     * Prédiction de risque fournisseur (§4.6, §6.5) — score explicable servi par le
     * modèle d'{@code ai-service}. Distinct de {@code /statistics}, qui restitue le
     * score de qualité OBSERVÉ ; ici on anticipe.
     */
    @GetMapping("/{id}/risk-prediction")
    public SupplierDto.RiskPrediction riskPrediction(@PathVariable UUID id) {
        return riskPrediction.predict(id);
    }

    // ---- Suppliers ----

    @GetMapping
    public Page<SupplierDto.SupplierResponse> list(
            @RequestParam(required = false) SupplierStatus status,
            @RequestParam(required = false) SupplierType type,
            @PageableDefault(size = 50) Pageable pageable) {
        return service.list(status, type, pageable);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission(Permission.SUPPLIER_MANAGE)
    public SupplierDto.SupplierResponse create(@Valid @RequestBody SupplierDto.CreateSupplierRequest req) {
        return service.create(req);
    }

    @GetMapping("/{id}")
    public SupplierDto.SupplierResponse get(@PathVariable UUID id) { return service.get(id); }

    @PatchMapping("/{id}")
    @RequiresPermission(Permission.SUPPLIER_MANAGE)
    public SupplierDto.SupplierResponse update(@PathVariable UUID id,
                                               @Valid @RequestBody SupplierDto.UpdateSupplierRequest req) {
        return service.update(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequiresPermission(Permission.SUPPLIER_MANAGE)
    public void delete(@PathVariable UUID id) { service.delete(id); }

    @PostMapping("/{id}/status/{target}")
    @RequiresPermission(Permission.SUPPLIER_MANAGE)
    public SupplierDto.SupplierResponse changeStatus(@PathVariable UUID id,
                                                     @PathVariable SupplierStatus target,
                                                     @Valid @RequestBody SupplierDto.StatusChangeRequest req) {
        return service.changeStatus(id, target, req);
    }

    @GetMapping("/{id}/statistics")
    public SupplierDto.SupplierStatistics statistics(@PathVariable UUID id) {
        return service.statistics(id);
    }

    // ---- Audits ----

    @GetMapping("/{id}/audits")
    public Page<SupplierDto.AuditResponse> listAudits(@PathVariable UUID id,
                                                      @PageableDefault(size = 50) Pageable pageable) {
        return service.listAudits(id, pageable);
    }

    @PostMapping("/{id}/audits")
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission(Permission.SUPPLIER_MANAGE)
    public SupplierDto.AuditResponse addAudit(@PathVariable UUID id,
                                              @Valid @RequestBody SupplierDto.CreateAuditRequest req) {
        return service.addAudit(id, req);
    }

    // ---- Non-conformities ----

    /**
     * Les NC de tous les fournisseurs du tenant, filtrables. Le segment littéral
     * l'emporte sur {@code /{id}} : aucune collision avec la fiche d'un fournisseur.
     */
    @GetMapping("/non-conformities")
    public Page<SupplierDto.NonConformityResponse> listAllNc(
            @RequestParam(required = false) UUID supplierId,
            @RequestParam(required = false) NonConformityStatus status,
            @RequestParam(required = false) NonConformitySeverity severity,
            @PageableDefault(size = 50) Pageable pageable) {
        return service.listAllNonConformities(supplierId, status, severity, pageable);
    }

    /** La fiche PDF d'une NC, refaite à chaque demande. */
    @GetMapping(value = "/{id}/non-conformities/{ncId}/report", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> ncReport(@PathVariable UUID id, @PathVariable UUID ncId) {
        byte[] pdf = ncReport.render(id, ncId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("nc-fournisseur-" + ncId + ".pdf").build().toString())
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @GetMapping("/{id}/non-conformities")
    public Page<SupplierDto.NonConformityResponse> listNc(@PathVariable UUID id,
                                                          @PageableDefault(size = 50) Pageable pageable) {
        return service.listNonConformities(id, pageable);
    }

    @PostMapping("/{id}/non-conformities")
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission(Permission.SUPPLIER_NC_DECLARE)
    public SupplierDto.NonConformityResponse addNc(
            @PathVariable UUID id,
            @Valid @RequestBody SupplierDto.CreateNonConformityRequest req) {
        return service.addNonConformity(id, req);
    }

    @PatchMapping("/{id}/non-conformities/{ncId}")
    @RequiresPermission(Permission.SUPPLIER_NC_PROCESS)
    public SupplierDto.NonConformityResponse updateNc(
            @PathVariable UUID id, @PathVariable UUID ncId,
            @Valid @RequestBody SupplierDto.UpdateNonConformityRequest req) {
        return service.updateNonConformity(id, ncId, req);
    }

    // ---- Certificates ----

    @GetMapping("/{id}/certificates")
    public Page<SupplierDto.CertificateResponse> listCerts(@PathVariable UUID id,
                                                           @PageableDefault(size = 50) Pageable pageable) {
        return service.listCertificates(id, pageable);
    }

    @PostMapping("/{id}/certificates")
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission(Permission.SUPPLIER_DOCUMENT_MANAGE)
    public SupplierDto.CertificateResponse addCert(
            @PathVariable UUID id,
            @Valid @RequestBody SupplierDto.CreateCertificateRequest req) {
        return service.addCertificate(id, req);
    }

    @DeleteMapping("/{id}/certificates/{certId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequiresPermission(Permission.SUPPLIER_DOCUMENT_MANAGE)
    public void deleteCert(@PathVariable UUID id, @PathVariable UUID certId) {
        service.deleteCertificate(id, certId);
    }
}
