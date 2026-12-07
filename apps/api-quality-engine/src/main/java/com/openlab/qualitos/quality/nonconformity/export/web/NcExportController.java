package com.openlab.qualitos.quality.nonconformity.export.web;

import com.openlab.qualitos.quality.export.domain.ExportLabels;
import com.openlab.qualitos.quality.export.web.ExportHeaders;
import com.openlab.qualitos.quality.export.web.ExportRequest;

import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.authz.web.RequiresPermission;
import com.openlab.qualitos.quality.nonconformity.NcCategory;
import com.openlab.qualitos.quality.nonconformity.NcOrigin;
import com.openlab.qualitos.quality.nonconformity.NcSeverity;
import com.openlab.qualitos.quality.nonconformity.NcStatus;
import com.openlab.qualitos.quality.nonconformity.export.application.NcExportFilter;
import com.openlab.qualitos.quality.nonconformity.export.application.NcExportService;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * L'extraction d'un registre d'écarts en classeur.
 *
 * <p>EN POST, bien que ce soit une lecture : la demande porte les libellés de
 * dix-sept colonnes dans la langue du demandeur, ce qui ne tient pas dans une
 * URL. Elle n'écrit rien — d'où {@code readOnly}.
 */
@RestController
@RequestMapping("/api/v1/nc")
public class NcExportController {

    static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /**
     * Le nom posé quand le demandeur n'en propose pas.
     *
     * <p>Sans accent ni espace, et il n'est PAS un libellé à lire : c'est un
     * nom de fichier de repli, que l'écran remplace toujours par le sien.
     */
    private static final String NOM_PAR_DEFAUT = "export.xlsx";

    private final NcExportService service;

    public NcExportController(NcExportService service) {
        this.service = service;
    }

    @PostMapping(value = "/export.xlsx", produces = XLSX)
    @RequiresPermission(Permission.NC_VIEW_ALL)
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> export(
            @Valid @RequestBody ExportRequest request,
            // LES MEMES PARAMETRES QUE LA LISTE, aux mêmes noms : le bouton est
            // posé au-dessus d'une liste filtrée et doit extraire celle-là.
            @RequestParam(required = false) List<NcStatus> status,
            @RequestParam(required = false) NcSeverity severity,
            @RequestParam(required = false) NcCategory category,
            @RequestParam(required = false) String subcategoryCode,
            @RequestParam(required = false) NcOrigin origin,
            @RequestParam(required = false) UUID productId,
            // `q`, DU MEME NOM QUE SUR LA LISTE : un nom different ici
            // laisserait la recherche en vigueur a l'ecran sans effet sur le
            // fichier, sans que rien ne le signale.
            @RequestParam(required = false) String q) {

        NcExportFilter filtre = new NcExportFilter(
                origin, status, severity, category, subcategoryCode, productId, q);
        // Les tables passent TELLES QUELLES : `ExportLabels` normalise lui-meme
        // ce qui vient d'une requete -- table nulle, cles en minuscules, valeurs
        // vides. Un second nettoyage ici aurait fini par differer du sien.
        ExportLabels libelles = new ExportLabels(request.headers(), request.values());

        byte[] contenu = service.export(
                request.columns(), filtre, libelles, onglet(request.sheetName()));

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(nomDeFichier(request.fileName()), StandardCharsets.UTF_8)
                        .build().toString())
                .contentType(MediaType.parseMediaType(XLSX))
                .body(contenu);
    }

    /** Ce qu'Excel refuse dans un nom d'onglet. */
    /**
     * Le nom d'onglet proposé, assaini par {@link ExportHeaders}.
     *
     * <p>Le défaut est ici, et non dans le socle : « Export » est le mot de ce
     * module, pas une règle de sécurité.
     */
    static String onglet(String propose) {
        return ExportHeaders.onglet(propose, "Export");
    }

    /**
     * Le nom du fichier, débarrassé de ce qui n'y a pas sa place.
     *
     * <p>Un saut de ligne dans un nom de fichier COUPE L'EN-TÊTE HTTP et permet
     * d'en injecter d'autres ; un séparateur de chemin fait sortir du dossier de
     * téléchargement. Le nom vient de l'écran, donc d'une requête : il se
     * nettoie, il ne se suppose pas propre.
     */
    /** Le nom de fichier proposé, assaini par {@link ExportHeaders}. */
    static String nomDeFichier(String propose) {
        return ExportHeaders.nomDeFichier(propose, NOM_PAR_DEFAUT, ".xlsx");
    }
}
