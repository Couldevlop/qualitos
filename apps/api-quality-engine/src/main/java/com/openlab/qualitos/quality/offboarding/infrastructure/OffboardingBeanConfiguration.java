package com.openlab.qualitos.quality.offboarding.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.blockchain.domain.BlockchainAnchorPort;
import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import com.openlab.qualitos.quality.offboarding.application.OffboardingService;
import com.openlab.qualitos.quality.offboarding.domain.OffboardingJobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

import javax.sql.DataSource;
import java.time.Clock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Assemble la fin de contrat côté moteur (ADR 0163). */
@Configuration
public class OffboardingBeanConfiguration {

    private static final Logger log = LoggerFactory.getLogger(OffboardingBeanConfiguration.class);

    /**
     * Un seul fil : deux fins de contrat simultanées liraient et écriraient
     * des archives de plusieurs gigaoctets en même temps sur le même volume
     * temporaire. Elles attendent leur tour.
     */
    @Bean(destroyMethod = "shutdown")
    ExecutorService offboardingExecutor() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "offboarding");
            t.setDaemon(true);
            return t;
        });
    }

    @Bean
    OffboardingJobRepository offboardingJobRepository(OffboardingJobJpaRepository repository, ObjectMapper json) {
        return new OffboardingJobRepositoryAdapter(repository, json);
    }

    @Bean
    OffboardingService offboardingService(OffboardingJobRepository jobs,
                                          DataSource dataSource,
                                          ObjectProvider<ObjectStorage> storage,
                                          HybridSignatureService signer,
                                          ObjectMapper json,
                                          AiGatewayClient ai,
                                          BlockchainAnchorPort blockchain,
                                          ExecutorService offboardingExecutor,
                                          Clock clock) {
        ObjectStorage store = storage.getIfAvailable();
        return new OffboardingService(jobs, new TempFileStaging(),
                new ZipTenantArchiveAdapter(dataSource, store, signer, json),
                new JdbcTenantDataEraser(dataSource),
                new StorageTenantFilesEraser(store),
                new AiRagCollectionEraser(ai),
                new StorageArchiveLink(store),
                new PlatformCertificateAnchor(blockchain),
                new JwtActorProvider(),
                signer, offboardingExecutor, clock);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void failInterruptedJobs(ApplicationReadyEvent event) {
        int n = event.getApplicationContext().getBean(OffboardingService.class).failInterrupted();
        if (n > 0) {
            log.warn("offboarding.jobs.interrupted count={}", n);
        }
    }
}
