package com.openlab.qualitos.quality.supplier.ncrecurrence.infrastructure;

import com.openlab.qualitos.quality.nonconformity.NcCategory;
import com.openlab.qualitos.quality.supplier.SupplierNonConformity;
import com.openlab.qualitos.quality.supplier.ncrecurrence.domain.SimilarSupplierNc;
import com.openlab.qualitos.quality.supplier.ncrecurrence.domain.SupplierRecurrenceLookup;
import com.openlab.qualitos.quality.supplier.ncrecurrence.domain.SupplierSimilarNcRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;

import java.util.List;
import java.util.UUID;

/**
 * Les écarts fournisseur antérieurs de même classement, lus en base.
 *
 * <p>La requête est écrite ICI, chez celui qui s'en sert, plutôt qu'ajoutée au
 * dépôt du paquet fournisseur : ce paquet est plat (§18.3), et l'élargir
 * étendrait la dette au lieu de la contenir.
 *
 * <p>La clause d'exclusion s'AJOUTE quand elle s'applique, au lieu d'être
 * neutralisée par {@code (:p is null or ...)} : un paramètre lié à {@code null}
 * n'a pas de type pour la base, et c'est le chemin NORMAL qui serait tombé —
 * à la création, l'écart courant n'existe pas encore.
 *
 * <p>Une catégorie que l'enum ne connaît pas ne ramène RIEN plutôt que de
 * lever : le paramètre vient d'une requête, et un libellé inconnu est une
 * question sans réponse, pas une panne.
 */
public class SupplierSimilarNcJpaAdapter implements SupplierSimilarNcRepository {

    private static final String BASE = """
            select n from SupplierNonConformity n
             where n.tenantId = :tenant
               and n.supplierId = :supplier
               and n.category = :category
               and n.natureCode = :nature
               and n.partNumber = :part
            """;

    private static final String SANS_L_ECART_COURANT = """
               and n.id <> :excluded
            """;

    private static final String ORDRE = " order by n.detectedOn desc";

    private final EntityManager em;

    public SupplierSimilarNcJpaAdapter(EntityManager em) {
        this.em = em;
    }

    @Override
    public List<SimilarSupplierNc> findSimilar(UUID tenantId, SupplierRecurrenceLookup lookup,
                                               UUID excluded, int limit) {
        NcCategory category = parse(lookup.category());
        if (category == null || limit <= 0) {
            return List.of();
        }
        String jpql = BASE + (excluded != null ? SANS_L_ECART_COURANT : "") + ORDRE;
        TypedQuery<SupplierNonConformity> q = em.createQuery(jpql, SupplierNonConformity.class)
                .setParameter("tenant", tenantId)
                .setParameter("supplier", lookup.supplierId())
                .setParameter("category", category)
                .setParameter("nature", lookup.natureCode())
                .setParameter("part", lookup.partNumber())
                .setMaxResults(limit);
        if (excluded != null) {
            q.setParameter("excluded", excluded);
        }
        return q.getResultList().stream().map(SupplierSimilarNcJpaAdapter::toDomain).toList();
    }

    private static NcCategory parse(String category) {
        try {
            return NcCategory.valueOf(category);
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    private static SimilarSupplierNc toDomain(SupplierNonConformity nc) {
        return new SimilarSupplierNc(nc.getId(), nc.getReference(), nc.getDescription(),
                nc.getSeverity() == null ? null : nc.getSeverity().name(),
                nc.getStatus() == null ? null : nc.getStatus().name(),
                nc.getDetectedOn());
    }
}
