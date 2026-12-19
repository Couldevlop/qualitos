package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import com.openlab.qualitos.quality.ai.guard.AiCallContext;
import com.openlab.qualitos.quality.ai.guard.AiGuard;
import com.openlab.qualitos.quality.ai.guard.AiQuotaExceededException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** L'admission passe par les garde-fous IA du client, et leur refus remonte tel quel. */
class AiGuardGenerationAdmissionTest {

    private static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Test
    void the_guards_of_the_tenant_decide() {
        AiGuard guard = mock(AiGuard.class);
        new AiGuardGenerationAdmission(guard).admit(TENANT);
        verify(guard).check(new AiCallContext(TENANT.toString(), AiGuardGenerationAdmission.OPERATION, 0));

        doThrow(new AiQuotaExceededException("Quota épuisé.")).when(guard).check(any());
        assertThatThrownBy(() -> new AiGuardGenerationAdmission(guard).admit(TENANT))
                .isInstanceOf(AiQuotaExceededException.class);
    }
}
