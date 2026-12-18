package com.openlab.qualitos.quality.docs.sealed.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.docs.DocumentRepository;
import com.openlab.qualitos.quality.docs.DocumentService;
import com.openlab.qualitos.quality.docs.DocumentVersionRepository;
import com.openlab.qualitos.quality.docs.sealed.application.SealedApprovalService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Le câblage de l'approbation scellée : le service est une classe simple, ses ports sont réalisés ici. */
@Configuration
public class SealedApprovalBeanConfiguration {

    @Bean
    public SealedApprovalService sealedApprovalService(DocumentRepository documents,
                                                       DocumentVersionRepository versions,
                                                       SealedApprovalJpaRepository seals, ObjectMapper objectMapper,
                                                       HybridSignatureService signer, DocumentService documentService,
                                                       AuditEventService auditEvents, Clock clock) {
        return new SealedApprovalService(
                new SealedApprovalRepositoryAdapter(documents, versions, seals, objectMapper),
                new HybridSealVerifier(signer),
                new GedLifecycleAdapter(versions, documentService),
                new SealedApprovalContextAdapters.Audit(auditEvents),
                new SealedApprovalContextAdapters.Tenant(),
                new SealedApprovalContextAdapters.Actor(),
                clock);
    }
}
