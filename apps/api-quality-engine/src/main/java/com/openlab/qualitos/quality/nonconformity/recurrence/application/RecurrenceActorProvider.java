package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import java.util.UUID;

/**
 * Port de contexte — qui agit.
 *
 * <p>Reconnaître une récidive peut renverser le verdict d'efficacité d'une
 * CAPA : la ligne porte donc le nom de qui l'a déclarée, comme toute décision
 * qui se justifie devant un auditeur.
 */
public interface RecurrenceActorProvider {

    /** L'identifiant du compte courant, {@code null} si la chaîne ne le donne pas. */
    UUID currentUserId();

    /** Son nom d'affichage, {@code null} si inconnu. */
    String currentUserName();
}
