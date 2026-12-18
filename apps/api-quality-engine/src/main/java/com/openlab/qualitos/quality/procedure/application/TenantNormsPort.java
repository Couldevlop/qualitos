package com.openlab.qualitos.quality.procedure.application;

import java.util.List;

/** Les codes des normes que le client a adoptées (Standards Hub). */
public interface TenantNormsPort {
    List<String> adoptedStandardCodes();
}
