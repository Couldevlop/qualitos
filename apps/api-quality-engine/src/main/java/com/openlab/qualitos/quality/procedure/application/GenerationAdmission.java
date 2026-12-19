package com.openlab.qualitos.quality.procedure.application;

import java.util.UUID;

/**
 * Le contrôle d'admission des garde-fous IA (débit, quota, disjoncteur du client),
 * passé AVANT toute inscription ou mise en file : une demande refusée ne prend
 * aucune place au fil de fond. Lève le refus des garde-fous (429, 503).
 */
public interface GenerationAdmission {

    void admit(UUID tenantId);
}
