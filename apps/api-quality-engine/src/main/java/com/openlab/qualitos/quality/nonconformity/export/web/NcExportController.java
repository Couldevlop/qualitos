package com.openlab.qualitos.quality.nonconformity.export.web;

import com.openlab.qualitos.quality.authz.domain.Permission;
import com.openlab.qualitos.quality.authz.web.RequiresPermission;
import com.openlab.qualitos.quality.nonconformity.NcCategory;
import com.openlab.qualitos.quality.nonconformity.NcOrigin;
import com.openlab.qualitos.quality.nonconformity.NcSeverity;
import com.openlab.qualitos.quality.nonconformity.NcStatus;
import com.openlab.qualitos.quality.nonconformity.export.application.NcExportFilter;
import com.openlab.qualitos.quality.nonconformity.export.application.NcExportService;
import com.openlab.qualitos.quality.nonconformity.export.domain.NcExportLabels;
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
            @Valid @RequestBody NcExportDto.Request request,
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
        NcExportLabels libelles = new NcExportLabels(
                mapOuVide(request.headers()), mapOuVide(request.values()));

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
    private static final String INTERDITS_ONGLET = ":\\/?*[]";

    /**
     * Ce qui COUPE UN EN-TETE HTTP, et permet donc d'en injecter d'autres.
     *
     * <p>Le guillemet aussi : il ferme le parametre {@code filename} de
     * l'en-tete et laisserait ecrire ce qui suit.
     */
    private static final String COUPE_ENTETE = "\r\n\t\"";

    /** Ce qui ferait sortir du dossier de telechargement. */
    private static final String CHEMIN = "/\\";

    /**
     * Le texte prive de ces caracteres.
     *
     * <p>Sans expression reguliere : une classe de caracteres se relit mal des
     * qu'elle contient l'antislash et le crochet, et c'est precisement ce qu'il
     * faut ecarter ici. Un remplacant nul efface au lieu de remplacer.
     */
    private static String sans(String texte, String interdits, char remplacant) {
        StringBuilder propre = new StringBuilder(texte.length());
        for (char c : texte.toCharArray()) {
            if (interdits.indexOf(c) < 0) {
                propre.append(c);
            } else if (remplacant != 0) {
                propre.append(remplacant);
            }
        }
        return propre.toString();
    }

    private static Map<String, String> mapOuVide(Map<String, String> source) {
        return source == null ? Map.of() : source;
    }

    /**
     * Le nom de l'onglet, ramené à ce qu'un tableur accepte.
     *
     * <p>Excel refuse {@code : \ / ? * [ ]} et plus de 31 caractères — un nom
     * refusé ferait échouer l'écriture entière, donc un classeur vide pour un
     * nom d'onglet.
     */
    static String onglet(String propose) {
        if (propose == null || propose.isBlank()) {
            return "Export";
        }
        String propre = sans(propose.strip(), INTERDITS_ONGLET, ' ').strip();
        if (propre.isBlank()) {
            return "Export";
        }
        return propre.length() > 31 ? propre.substring(0, 31).strip() : propre;
    }

    /**
     * Le nom du fichier, débarrassé de ce qui n'y a pas sa place.
     *
     * <p>Un saut de ligne dans un nom de fichier COUPE L'EN-TÊTE HTTP et permet
     * d'en injecter d'autres ; un séparateur de chemin fait sortir du dossier de
     * téléchargement. Le nom vient de l'écran, donc d'une requête : il se
     * nettoie, il ne se suppose pas propre.
     */
    static String nomDeFichier(String propose) {
        if (propose == null || propose.isBlank()) {
            return NOM_PAR_DEFAUT;
        }
        String propre = sans(sans(propose.strip(), COUPE_ENTETE, (char) 0), CHEMIN, '-');
        if (propre.isBlank()) {
            return NOM_PAR_DEFAUT;
        }
        return propre.endsWith(".xlsx") ? propre : propre + ".xlsx";
    }
}
