package com.openlab.qualitos.core.offboarding.infrastructure;

import com.openlab.qualitos.core.common.CurrentUser;
import com.openlab.qualitos.core.offboarding.application.OffboardingPorts;

import java.util.UUID;

/** L'éditeur qui agit, lu du jeton validé. */
public class CurrentUserActor implements OffboardingPorts.Actor {

    @Override
    public UUID currentUserId() {
        return CurrentUser.requireUserId();
    }
}
