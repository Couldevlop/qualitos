package com.openlab.qualitos.quality.pdca.infrastructure;

import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import com.openlab.qualitos.quality.pdca.application.PdcaService;
import com.openlab.qualitos.quality.pdca.application.PdcaStepEvidenceService;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleRepository;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidenceRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class PdcaBeanConfiguration {

    @Bean
    public PdcaService pdcaService(PdcaCycleRepository cycles, Clock clock) {
        return new PdcaService(cycles, new TenantContextProvider(), clock);
    }

    @Bean
    public PdcaStepEvidenceService pdcaStepEvidenceService(PdcaStepEvidenceRepository evidences,
                                                           PdcaCycleRepository cycles,
                                                           ObjectProvider<ObjectStorage> storage,
                                                           AuditEventService auditEvents,
                                                           Clock clock) {
        return new PdcaStepEvidenceService(evidences, cycles, new ObjectEvidenceStorage(storage),
                new AuditLogEvidenceTrail(auditEvents), new TenantContextProvider(), clock);
    }
}
