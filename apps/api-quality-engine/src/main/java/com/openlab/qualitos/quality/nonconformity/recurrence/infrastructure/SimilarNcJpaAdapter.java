package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import com.openlab.qualitos.quality.nonconformity.NcCategory;
import com.openlab.qualitos.quality.nonconformity.NonConformity;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.RecurrenceLookup;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.SimilarNc;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.SimilarNcRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;

import java.util.List;
import java.util.UUID;

/**
 * Les écarts antérieurs de même classement, lus en base.
 *
 * <p>La requête est écrite ICI, chez celui qui s'en sert, plutôt qu'ajoutée au
 * dépôt du paquet d'écarts : ce paquet est plat (§18.3), et l'élargir
 * étendrait la dette au lieu de la contenir.
 *
 * <p>La PORTÉE du lecteur (ADR 0081) est dans la requête, pas dans un filtre
 * posé après coup : sans elle, cet écran proposerait à chacun les écarts de
 * ses collègues, et la borne de dix lignes aurait été remplie par des écarts
 * qu'il n'a pas le droit de voir.
 *
 * <p>Une catégorie que l'enum ne connaît pas ne ramène RIEN plutôt que de
 * lever : le paramètre vient d'une requête, et un libellé inconnu est une
 * question sans réponse, pas une panne.
 */
public class SimilarNcJpaAdapter implements SimilarNcRepository {

    /*
     * Les clauses facultatives sont AJOUTEES quand elles s'appliquent, au lieu
     * d'etre neutralisees par `(:p is null or ...)`. Un parametre lie a null
     * n'a pas de type pour la base : PostgreSQL refuse un `uuid` qu'il ne peut
     * pas deviner, et c'est le chemin NORMAL qui serait tombe -- a la creation
     * l'ecart courant n'existe pas encore (rien a exclure), et un lecteur qui
     * voit tout n'a pas de restriction. Le reste de l'application compose ses
     * predicats de la meme facon (voir NcService.findAll).
     */
    private static final String BASE = """
            select n from NonConformity n
             where n.tenantId = :tenant
               and n.category = :category
               and n.subcategoryCode = :nature
               and n.productId = :product
            """;

    private static final String SANS_L_ECART_COURANT = """
               and n.id <> :excluded
            """;

    private static final String DU_SEUL_DECLARANT = """
               and n.reporterId = :onlyReporter
            """;

    private static final String ORDRE = " order by n.detectedAt desc";

    private final EntityManager em;

    public SimilarNcJpaAdapter(EntityManager em) {
        this.em = em;
    }

    @Override
    public List<SimilarNc> findSimilar(UUID tenantId, RecurrenceLookup lookup, UUID excluded,
                                       ReaderScope scope, int limit) {
        NcCategory category = parse(lookup.category());
        if (category == null || limit <= 0) {
            return List.of();
        }
        StringBuilder jpql = new StringBuilder(BASE);
        if (excluded != null) {
            jpql.append(SANS_L_ECART_COURANT);
        }
        if (scope.restricted()) {
            jpql.append(DU_SEUL_DECLARANT);
        }
        jpql.append(ORDRE);

        TypedQuery<NonConformity> q = em.createQuery(jpql.toString(), NonConformity.class)
                .setParameter("tenant", tenantId)
                .setParameter("category", category)
                .setParameter("nature", lookup.natureCode())
                .setParameter("product", lookup.productId())
                .setMaxResults(limit);
        if (excluded != null) {
            q.setParameter("excluded", excluded);
        }
        if (scope.restricted()) {
            q.setParameter("onlyReporter", scope.onlyReporterId());
        }
        return q.getResultList().stream().map(SimilarNcJpaAdapter::toDomain).toList();
    }

    private static NcCategory parse(String category) {
        try {
            return NcCategory.valueOf(category);
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    private static SimilarNc toDomain(NonConformity nc) {
        return new SimilarNc(nc.getId(), nc.getReference(), nc.getTitle(),
                nc.getSeverity() == null ? null : nc.getSeverity().name(),
                nc.getDetectedAt());
    }
}
