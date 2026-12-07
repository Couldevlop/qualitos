package com.openlab.qualitos.quality.supplier.ncrecurrence.application;

import java.util.UUID;

/** Port de contexte — qui déclare la récidive (§18.3 #2). */
public interface SupplierRecurrenceActorProvider {

    UUID currentUserId();

    String currentUserName();
}
