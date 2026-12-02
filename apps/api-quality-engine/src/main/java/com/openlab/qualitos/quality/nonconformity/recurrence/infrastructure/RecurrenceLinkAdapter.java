package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.RecurrenceLink;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.RecurrenceLinkRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Realise le port de persistance des liens de recidive. */
@Component
public class RecurrenceLinkAdapter implements RecurrenceLinkRepository {

    private final RecurrenceLinkJpaRepository repository;

    public RecurrenceLinkAdapter(RecurrenceLinkJpaRepository repository) {
        this.repository = repository;
    }

    /**
     * <p><b>Pourquoi lire avant d'ecrire</b> plutot que de tenter l'insertion et
     * rattraper la violation d'unicite : une contrainte violee marque la
     * transaction comme devant etre annulee, et ferait donc perdre la date de
     * fabrication ecrite juste avant. Un declarant qui coche deux fois -- deux
     * onglets, un double envoi -- n'a rien fait de mal ; son geste ne doit pas
     * defaire le precedent. La contrainte de la base reste la, en dernier
     * recours, contre les ecritures concurrentes.
     */
    @Override
    public List<RecurrenceLink> saveNew(UUID tenantId, List<RecurrenceLink> links) {
        if (links.isEmpty()) {
            return List.of();
        }
        UUID ncId = links.get(0).ncId();
        List<UUID> vises = links.stream().map(RecurrenceLink::previousNcId).toList();

        Set<UUID> dejaPoses = new HashSet<>();
        for (RecurrenceLinkJpaEntity existant
                : repository.findByTenantIdAndNcIdAndPreviousNcIdIn(tenantId, ncId, vises)) {
            dejaPoses.add(existant.getPreviousNcId());
        }

        List<RecurrenceLinkJpaEntity> aEcrire = new ArrayList<>();
        for (RecurrenceLink lien : links) {
            if (!dejaPoses.contains(lien.previousNcId())) {
                aEcrire.add(new RecurrenceLinkJpaEntity(UUID.randomUUID(), tenantId,
                        lien.ncId(), lien.previousNcId(), lien.declaredBy(), lien.declaredAt()));
            }
        }
        repository.saveAll(aEcrire);

        return findDeclaredBy(tenantId, ncId);
    }

    @Override
    public List<RecurrenceLink> findDeclaredBy(UUID tenantId, UUID ncId) {
        return enLiens(repository.findByTenantIdAndNcIdOrderByDeclaredAtAsc(tenantId, ncId));
    }

    @Override
    public List<RecurrenceLink> findRecurrencesOf(UUID tenantId, UUID previousNcId) {
        return enLiens(
                repository.findByTenantIdAndPreviousNcIdOrderByDeclaredAtAsc(tenantId, previousNcId));
    }

    private List<RecurrenceLink> enLiens(List<RecurrenceLinkJpaEntity> lignes) {
        List<RecurrenceLink> liens = new ArrayList<>(lignes.size());
        for (RecurrenceLinkJpaEntity l : lignes) {
            liens.add(new RecurrenceLink(l.getId(), l.getNcId(), l.getPreviousNcId(),
                    l.getDeclaredBy(), l.getDeclaredAt()));
        }
        return List.copyOf(liens);
    }
}
