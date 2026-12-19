package com.openlab.qualitos.quality.procedure.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.blockchain.domain.BlockchainAnchorPort;
import com.openlab.qualitos.quality.docs.DocumentFileService;
import com.openlab.qualitos.quality.docs.DocumentService;
import com.openlab.qualitos.quality.docs.sealed.application.SealedApprovalService;
import com.openlab.qualitos.quality.ims.domain.port.TenantStandardCodesProvider;
import com.openlab.qualitos.quality.procedure.application.GedGroundingPort;
import com.openlab.qualitos.quality.procedure.application.GenerationExecutor;
import com.openlab.qualitos.quality.procedure.application.ProcedureRenderPort;
import com.openlab.qualitos.quality.procedure.application.ProcedureService;
import com.openlab.qualitos.quality.procedure.application.WebSearchPort;
import com.openlab.qualitos.quality.ai.guard.AiGuard;
import com.openlab.qualitos.quality.procedure.infrastructure.generation.AiGuardGenerationAdmission;
import com.openlab.qualitos.quality.procedure.infrastructure.generation.BackgroundGenerationExecutor;
import com.openlab.qualitos.quality.procedure.infrastructure.generation.GenerationFailureAdapter;
import com.openlab.qualitos.quality.procedure.infrastructure.generation.GenerationJobRepositoryAdapter;
import com.openlab.qualitos.quality.procedure.infrastructure.generation.ProcedureGenerationJobJpaRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;

/**
 * Le câblage du module : le service est une classe simple, ses ports sont réalisés
 * ici. Les adaptateurs de rendu, de GED et de recherche web sont des composants du
 * module (paquets {@code render}, {@code grounding}, {@code websearch}).
 */
@Configuration
public class ProcedureBeanConfiguration {

    /** Le fil de fond des générations par l'IA, arrêté avec le contexte. */
    @Bean(destroyMethod = "shutdown")
    public GenerationExecutor procedureGenerationExecutor() {
        return new BackgroundGenerationExecutor();
    }

    @Bean
    public ProcedureService procedureService(ProcedureJpaRepository jpa, ObjectMapper objectMapper,
                                             AiGatewayClient ai, ProcedureRenderPort render,
                                             GedGroundingPort ged, WebSearchPort web,
                                             TenantStandardCodesProvider standards,
                                             com.openlab.qualitos.quality.derogation.application.DirectoryPort core,
                                             HybridSignatureService signer, BlockchainAnchorPort blockchain,
                                             AuditEventService auditEvents, DocumentService documents,
                                             DocumentFileService files, SealedApprovalService sealedApprovals,
                                             PlatformTransactionManager transactionManager,
                                             ProcedureGenerationJobJpaRepository generationJobs,
                                             GenerationExecutor generationExecutor, AiGuard aiGuard,
                                             Clock clock) {
        return new ProcedureService(
                new ProcedureRepositoryAdapter(jpa, new ProcedureMapper(objectMapper)),
                new AiProcedureAdapter(ai, objectMapper),
                render, ged, web,
                new ProcedureContextAdapters.Norms(standards),
                new ProcedureContextAdapters.Directory(core),
                new ProcedureContextAdapters.Seal(signer, blockchain),
                new ProcedureContextAdapters.Audit(auditEvents),
                new GedPublicationAdapter(documents, files, sealedApprovals),
                new ProcedureContextAdapters.Screening(ai),
                new ProcedureContextAdapters.Transactions(transactionManager),
                new GenerationJobRepositoryAdapter(generationJobs),
                generationExecutor,
                new AiGuardGenerationAdmission(aiGuard),
                new GenerationFailureAdapter(),
                new ProcedureContextAdapters.Tenant(),
                new ProcedureContextAdapters.Actor(),
                clock);
    }
}
