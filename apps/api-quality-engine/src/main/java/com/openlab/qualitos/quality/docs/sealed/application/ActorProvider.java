package com.openlab.qualitos.quality.docs.sealed.application;

import java.util.UUID;

/** L'utilisateur du jeton, qui verse l'approbation scellée. */
public interface ActorProvider {

    UUID currentUserId();
}
