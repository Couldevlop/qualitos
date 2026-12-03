package com.openlab.qualitos.quality.nonconformity.export.infrastructure;

import com.openlab.qualitos.quality.nonconformity.NcDto;
import com.openlab.qualitos.quality.nonconformity.NcService;
import com.openlab.qualitos.quality.nonconformity.export.application.NcExportFilter;
import com.openlab.qualitos.quality.nonconformity.export.application.NcExportRowsPort;
import com.openlab.qualitos.quality.nonconformity.export.domain.NcExportRow;
import com.openlab.qualitos.quality.nonconformity.subcategory.NcSubcategoryCatalog;
import com.openlab.qualitos.quality.product.domain.Product;
import com.openlab.qualitos.quality.product.domain.ProductLookup;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les écarts à extraire, lus par la LISTE elle-même.
 *
 * <p><b>Aucune seconde requête écrite à la main.</b> L'extraction doit rendre
 * exactement ce que l'écran montre : mêmes filtres, même client issu du jeton,
 * et surtout <b>même portée de lecture</b> (ADR 0081) — un lecteur restreint à
 * ses propres déclarations n'extrait pas celles des autres. Réécrire ici la
 * spécification de la liste aurait donné deux filtrages à maintenir, et le
 * jour où l'un des deux change, le fichier cesse silencieusement de
 * correspondre à la liste. C'est exactement le genre d'écart qu'une extraction
 * ne permet pas de remarquer : elle part par courriel.
 *
 * <p>Ce que cet adaptateur ajoute, la liste ne le porte pas : le libellé du
 * PRODUIT et celui de la NATURE. L'écran les traduit lui-même à partir des
 * catalogues qu'il a chargés ; un classeur, non — et un identifiant technique
 * n'a rien à faire dans un fichier remis à un client.
 */
@Component("ncExportRowsAdapter")
public class NcExportRowsAdapter implements NcExportRowsPort {

    private final NcService nonConformities;
    private final NcSubcategoryCatalog subcategories;
    private final ProductLookup products;

    public NcExportRowsAdapter(NcService nonConformities, NcSubcategoryCatalog subcategories,
                               ProductLookup products) {
        this.nonConformities = nonConformities;
        this.subcategories = subcategories;
        this.products = products;
    }

    @Override
    public List<NcExportRow> rows(UUID tenantId, NcExportFilter filter, int limite) {
        // L'ORDRE DU REGISTRE, comme la liste : le plus récent d'abord. Un
        // classeur dont les lignes arrivent dans un ordre indéterminé ne se
        // compare pas d'une extraction à l'autre.
        List<NcDto.Response> ecarts = nonConformities.findAll(
                filter.status(), filter.severity(), filter.category(), filter.subcategoryCode(),
                filter.origin(), filter.productId(), filter.search(),
                PageRequest.of(0, limite, Sort.by(Sort.Direction.DESC, "createdAt"))
        ).getContent();

        // UNE SEULE RÉSOLUTION PAR PRODUIT, pas une par ligne : deux mille
        // écarts sur trente produits feraient deux mille lectures là où trente
        // suffisent.
        Map<UUID, String> produits = libellesDesProduits(ecarts);

        List<NcExportRow> lignes = new ArrayList<>(ecarts.size());
        for (NcDto.Response nc : ecarts) {
            lignes.add(new NcExportRow(
                    nc.reference(),
                    nc.title(),
                    nc.customerName(),
                    // EN CODE BRUT : c'est le demandeur qui fournit les mots,
                    // parce que lui seul sait dans quelle langue il lit.
                    nc.category() == null ? null : nc.category().name(),
                    // DÉJÀ RÉSOLUE : son libellé vient du catalogue du client,
                    // que chaque client règle lui-même (ADR 0103), et non d'une
                    // table de traduction.
                    subcategories.resolve(nc.subcategoryCode(), nc.category()),
                    nc.severity() == null ? null : nc.severity().name(),
                    nc.status() == null ? null : nc.status().name(),
                    nc.origin() == null ? null : nc.origin().name(),
                    nc.productId() == null ? null : produits.get(nc.productId()),
                    nc.batchNumber(),
                    nc.reporterName(),
                    nc.detectedAt(),
                    nc.createdAt(),
                    nc.description(),
                    nc.rootCause(),
                    nc.resolvedAt(),
                    nc.closedAt()));
        }
        return List.copyOf(lignes);
    }

    private Map<UUID, String> libellesDesProduits(List<NcDto.Response> ecarts) {
        Map<UUID, String> libelles = new HashMap<>();
        for (NcDto.Response nc : ecarts) {
            UUID id = nc.productId();
            if (id == null || libelles.containsKey(id)) {
                continue;
            }
            // Un produit supprimé depuis laisse la cellule VIDE plutôt qu'un
            // identifiant technique : un UUID dans un classeur remis à un
            // client ne lui apprend rien.
            products.findById(id).map(NcExportRowsAdapter::libelle)
                    .ifPresent(label -> libelles.put(id, label));
        }
        return libelles;
    }

    /**
     * Le code ET la désignation.
     *
     * <p>Le code seul ne dit pas de quelle pièce il s'agit, la désignation
     * seule ne se retrouve pas au magasin.
     *
     * <p>Aucune garde sur le vide : l'agrégat {@code Product} refuse à la
     * construction un code hors motif et une désignation vide. Un repli écrit
     * ici serait du code qu'aucun appel ne peut atteindre — donc ni exécuté, ni
     * vérifié, et faussement rassurant.
     */
    private static String libelle(Product produit) {
        return produit.getCode() + " — " + produit.getDesignation();
    }
}
