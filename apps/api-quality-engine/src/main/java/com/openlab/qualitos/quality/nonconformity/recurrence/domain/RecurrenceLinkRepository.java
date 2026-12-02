package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import java.util.List;
import java.util.UUID;

/**
 * Port de persistance des liens de recidive, <b>declare par le domaine qui s'en
 * sert</b> et realise dans {@code infrastructure} (CLAUDE.md §18.3 #3).
 *
 * <p>Aucune signature n'emprunte au cadre : ni {@code Page}, ni
 * {@code Pageable}, ni entite JPA (§18.3 #4). Le client arrive en argument, il
 * ne se lit pas dans un contexte statique (§18.3 #2).
 */
public interface RecurrenceLinkRepository {

    /**
     * Enregistre les liens qui manquent et rend ceux qui existent desormais.
     *
     * <p>Idempotent a dessein : re-declarer un lien deja pose n'est pas une
     * erreur -- deux onglets ouverts, un double envoi, une reprise -- et la base
     * le refuse de son cote par une contrainte d'unicite.
     */
    List<RecurrenceLink> saveNew(UUID tenantId, List<RecurrenceLink> links);

    /** Les ecarts que {@code ncId} repete. */
    List<RecurrenceLink> findDeclaredBy(UUID tenantId, UUID ncId);

    /** Les ecarts qui repetent {@code previousNcId} -- la lecture de l'onglet. */
    List<RecurrenceLink> findRecurrencesOf(UUID tenantId, UUID previousNcId);
}
