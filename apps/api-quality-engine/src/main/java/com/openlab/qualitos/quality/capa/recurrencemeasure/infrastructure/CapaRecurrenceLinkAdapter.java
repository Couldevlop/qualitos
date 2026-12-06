package com.openlab.qualitos.quality.capa.recurrencemeasure.infrastructure;

import com.openlab.qualitos.quality.capa.recurrencemeasure.application.CapaRecurrenceLinkPort;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Les écarts déclarés récidives des écarts d'origine, EN UN SEUL APPEL.
 *
 * <p>Une requête par ligne aurait fait une centaine d'allers-retours sur un
 * registre ordinaire, et c'est le chemin chaud de cet écran (§22 #8). La
 * jointure porte sur la table de liens et sur l'écart récidivant : c'est ce
 * dernier qui détient le jour de fabrication, et c'est ce jour qui situe la
 * récidive par rapport à la clôture.
 */
@Component
public class CapaRecurrenceLinkAdapter implements CapaRecurrenceLinkPort {

    private static final String REQUETE = """
            select l.previousNcId as source, n.id as ncId, n.reference as reference,
                   n.title as title, n.manufacturedOn as manufacturedOn
              from NcRecurrenceLinkJpaEntity l
              join NonConformity n on n.id = l.ncId and n.tenantId = l.tenantId
             where l.tenantId = :tenant
               and l.previousNcId in :sources
             order by n.detectedAt asc
            """;

    private final EntityManager em;

    public CapaRecurrenceLinkAdapter(EntityManager em) {
        this.em = em;
    }

    @Override
    public List<RecurrentNc> recurrencesOf(UUID tenantId, Collection<UUID> sourceNcIds) {
        if (sourceNcIds == null || sourceNcIds.isEmpty()) {
            // `in :sources` sur une liste vide est refusé par certains dialectes,
            // et la réponse est de toute façon connue.
            return List.of();
        }
        return em.createQuery(REQUETE, Tuple.class)
                .setParameter("tenant", tenantId)
                .setParameter("sources", sourceNcIds)
                .getResultList()
                .stream()
                .map(t -> new RecurrentNc(
                        t.get("source", UUID.class),
                        t.get("ncId", UUID.class),
                        t.get("reference", String.class),
                        t.get("title", String.class),
                        t.get("manufacturedOn", LocalDate.class)))
                .toList();
    }
}
