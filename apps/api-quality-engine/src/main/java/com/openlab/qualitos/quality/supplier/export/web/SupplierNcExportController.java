package com.openlab.qualitos.quality.supplier.export.web;

import com.openlab.qualitos.quality.export.domain.ExportLabels;
import com.openlab.qualitos.quality.export.web.ExportHeaders;
import com.openlab.qualitos.quality.export.web.ExportRequest;
import com.openlab.qualitos.quality.supplier.NonConformitySeverity;
import com.openlab.qualitos.quality.supplier.NonConformityStatus;
import com.openlab.qualitos.quality.supplier.export.application.SupplierNcExportFilter;
import com.openlab.qualitos.quality.supplier.export.application.SupplierNcExportService;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * EXTRAIRE LE REGISTRE DES ÉCARTS FOURNISSEURS en classeur.
 *
 * <p>Les filtres arrivent en paramètres de requête, AUX MÊMES NOMS que sur la
 * liste ({@code supplierId}, {@code status}, {@code severity}) : un nom
 * différent ici laisserait un filtre en vigueur à l'écran sans effet sur le
 * fichier, sans que rien ne le signale.
 *
 * <p>Le client n'est jamais lu du corps : il vient du jeton validé, par le
 * port {@code SupplierTenantProvider} (§18.2 #2).
 *
 * <p>{@code @Transactional} se pose ici, à la couche web (§18.3 #5), et en
 * lecture seule : l'extraction ne modifie rien, et la transaction tient le
 * temps que les lignes soient lues.
 */
@RestController
@RequestMapping("/api/v1/suppliers")
public class SupplierNcExportController {

    static final String XLSX =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private static final String NOM_PAR_DEFAUT = "export.xlsx";
    private static final String ONGLET_PAR_DEFAUT = "Export";

    private final SupplierNcExportService service;

    public SupplierNcExportController(SupplierNcExportService service) {
        this.service = service;
    }

    @PostMapping(value = "/non-conformities/export.xlsx", produces = XLSX)
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> export(
            @Valid @RequestBody ExportRequest request,
            @RequestParam(required = false) UUID supplierId,
            @RequestParam(required = false) NonConformityStatus status,
            @RequestParam(required = false) NonConformitySeverity severity) {

        SupplierNcExportFilter filtre = new SupplierNcExportFilter(supplierId, status, severity);
        // Les tables passent TELLES QUELLES : `ExportLabels` normalise lui-meme
        // ce qui vient d'une requete -- table nulle, cles en minuscules, valeurs
        // vides. Un second nettoyage ici aurait fini par differer du sien.
        ExportLabels libelles = new ExportLabels(request.headers(), request.values());

        byte[] contenu = service.export(
                request.columns(), filtre, libelles, onglet(request.sheetName()));

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, XLSX)
                // EN PIECE JOINTE, et le nom encode en UTF-8 : un nom japonais
                // ou arabe doit arriver lisible dans le dossier de
                // telechargement.
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(nomDeFichier(request.fileName()), StandardCharsets.UTF_8)
                        .build().toString())
                // JAMAIS DE CACHE : un registre d'ecarts change, et un classeur
                // relu depuis le cache ferait croire que rien n'a bouge.
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(contenu);
    }

    /**
     * Le nom d'onglet proposé, assaini par {@link ExportHeaders}.
     *
     * <p>Le défaut est ici, et non dans le socle : « Export » est le mot de ce
     * module, pas une règle de sécurité.
     */
    static String onglet(String propose) {
        return ExportHeaders.onglet(propose, ONGLET_PAR_DEFAUT);
    }

    /** Le nom de fichier proposé, assaini par {@link ExportHeaders}. */
    static String nomDeFichier(String propose) {
        return ExportHeaders.nomDeFichier(propose, NOM_PAR_DEFAUT, ".xlsx");
    }
}
