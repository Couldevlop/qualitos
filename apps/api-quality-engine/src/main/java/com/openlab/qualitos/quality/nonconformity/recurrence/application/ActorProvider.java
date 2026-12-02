package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import java.util.UUID;

/**
 * Port de contexte -- qui agit.
 *
 * <p>Un lien de recidive se rattache a son declarant : il decidera du sort
 * d'une CAPA, et une conclusion pareille ne peut pas etre anonyme. C'est
 * l'identite du COMPTE qui est rendue, celle du jeton valide, comme partout
 * ailleurs dans le moteur.
 */
public interface ActorProvider {

    UUID requireAccountId();
}
