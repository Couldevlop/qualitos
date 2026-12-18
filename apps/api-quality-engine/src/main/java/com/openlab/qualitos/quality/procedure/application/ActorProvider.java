package com.openlab.qualitos.quality.procedure.application;

import java.util.UUID;

/**
 * L'utilisateur courant : son compte ({@code sub} du jeton) et le nom qu'on inscrit
 * au journal. Celui qui signe vient TOUJOURS de l'identité authentifiée.
 */
public interface ActorProvider {

    UUID currentUserId();

    /** Le nom affiché de l'utilisateur, tel que le jeton le porte ; vide s'il n'en porte pas. */
    String currentUserName();
}
