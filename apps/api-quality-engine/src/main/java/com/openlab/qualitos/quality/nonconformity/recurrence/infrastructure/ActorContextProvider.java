package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import com.openlab.qualitos.quality.common.CurrentUser;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.ActorProvider;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Le declarant vient du jeton valide : c'est lui que le lien porte. */
@Component("ncRecurrenceActorContextProvider")
public class ActorContextProvider implements ActorProvider {

    @Override
    public UUID requireAccountId() {
        return CurrentUser.requireUserId();
    }
}
