package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import com.openlab.qualitos.quality.nonconformity.NcCategory;
import com.openlab.qualitos.quality.nonconformity.NcOrigin;
import com.openlab.qualitos.quality.nonconformity.NonConformity;
import com.openlab.qualitos.quality.nonconformity.NonConformityRepository;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.SimilarNcPort;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.SimilarityCriteria;
import com.openlab.qualitos.quality.product.domain.ProductLookup;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Cherche les ecarts passes qui partagent les trois criteres du declarant.
 *
 * <p><b>Les ecarts EXTERNES seulement</b> (« cherchees dans le backlog des NC
 * Ext ») : la mecanique juge si une reclamation client revient sur le meme
 * produit avec le meme constat. Melanger les constats internes y verserait des
 * detections d'atelier, qui ne disent pas la meme chose.
 *
 * <p><b>Les plus RECENTS d'abord</b> : ce sont ceux qu'un declarant reconnait,
 * et le plafond du service tronque la queue de liste, donc l'ordre decide de ce
 * qu'on voit.
 *
 * <p>La categorie arrive en texte depuis le domaine, qui n'emprunte rien au
 * cadre ni aux enumerations de persistance : c'est ici qu'elle se convertit,
 * et une valeur inconnue rend une liste vide plutot qu'une erreur -- un critere
 * qui ne correspond a aucune categorie ne correspond a aucun ecart.
 */
@Component
public class SimilarNcAdapter implements SimilarNcPort {

    private final NonConformityRepository nonConformities;
    private final ProductLookup produits;

    public SimilarNcAdapter(NonConformityRepository nonConformities, ProductLookup produits) {
        this.nonConformities = nonConformities;
        this.produits = produits;
    }

    @Override
    public List<SimilarNc> findSimilar(UUID tenantId, SimilarityCriteria criteria,
                                       UUID excludeNcId, int limit) {
        NcCategory categorie;
        try {
            categorie = NcCategory.valueOf(criteria.category());
        } catch (IllegalArgumentException inconnue) {
            return List.of();
        }

        List<NonConformity> trouves = nonConformities
                .findByTenantIdAndOriginAndCategoryAndSubcategoryCodeAndProductId(
                        tenantId, NcOrigin.EXTERNAL, categorie, criteria.subcategoryCode(),
                        criteria.productId(),
                        PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, "detectedAt")));

        // Le libelle du produit se resout UNE FOIS : le produit est l'un des
        // trois criteres, donc toutes les lignes portent le meme. Le lire par
        // ligne serait une requete par ligne pour une valeur constante.
        String libelleProduit = libelleDu(criteria.productId());

        List<SimilarNc> similaires = new ArrayList<>(trouves.size());
        for (NonConformity nc : trouves) {
            if (excludeNcId != null && excludeNcId.equals(nc.getId())) {
                continue;
            }
            similaires.add(new SimilarNc(nc.getId(), nc.getReference(), nc.getTitle(),
                    nc.getSeverity() == null ? null : nc.getSeverity().name(), libelleProduit));
        }
        return List.copyOf(similaires);
    }

    private String libelleDu(UUID productId) {
        return produits.findById(productId)
                .map(p -> p.getCode() + " — " + p.getDesignation())
                .orElse(null);
    }
}
