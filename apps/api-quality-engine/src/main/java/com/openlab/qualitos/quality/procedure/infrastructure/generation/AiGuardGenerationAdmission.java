package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import com.openlab.qualitos.quality.ai.guard.AiCallContext;
import com.openlab.qualitos.quality.ai.guard.AiGuard;
import com.openlab.qualitos.quality.procedure.application.GenerationAdmission;

import java.util.UUID;

/**
 * L'admission d'une génération par les garde-fous IA du client (OWASP LLM04) :
 * débit, quota journalier et disjoncteur, avant toute mise en file. La demande admise
 * compte pour une unité de débit et de quota ; les appels de la rédaction elle-même
 * passent ensuite chacun par les mêmes garde-fous.
 */
public class AiGuardGenerationAdmission implements GenerationAdmission {

    static final String OPERATION = "procedure-generation";

    private final AiGuard guard;

    public AiGuardGenerationAdmission(AiGuard guard) {
        this.guard = guard;
    }

    @Override
    public void admit(UUID tenantId) {
        guard.check(new AiCallContext(tenantId.toString(), OPERATION, 0));
    }
}
