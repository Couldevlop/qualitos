package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import java.util.UUID;

/**
 * Port de contexte -- le client courant.
 *
 * <p>Il ENTRE par ici au lieu d'etre lu en statique dans un contexte de
 * securite (CLAUDE.md §18.3 #2) : c'est ce qui permet de tester le service sans
 * jeton ni contexte Spring. Le client vient du JWT valide, jamais du corps de
 * la requete (regle 18.2 #2).
 */
public interface TenantProvider {

    UUID requireTenantId();
}
