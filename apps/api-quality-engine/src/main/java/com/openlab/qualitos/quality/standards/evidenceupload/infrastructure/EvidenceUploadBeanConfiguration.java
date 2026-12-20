package com.openlab.qualitos.quality.standards.evidenceupload.infrastructure;

import com.openlab.qualitos.quality.common.CurrentUser;
import com.openlab.qualitos.quality.docs.DocumentFileService;
import com.openlab.qualitos.quality.docs.DocumentService;
import com.openlab.qualitos.quality.standards.StandardsService;
import com.openlab.qualitos.quality.standards.evidenceupload.application.EvidenceUploadService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.UUID;

/** Câblage du dépôt de preuve : le cas d'usage est une classe simple, construite ici. */
@Configuration
public class EvidenceUploadBeanConfiguration {

    @Bean
    public EvidenceUploadService evidenceUploadService(DocumentService documents, DocumentFileService files,
                                                       StandardsService standards, Clock clock) {
        return new EvidenceUploadService(new GedEvidenceDepositAdapter(documents, files),
                new StandardsEvidenceLinkAdapter(standards), CurrentUser::requireUserId, clock, UUID::randomUUID);
    }
}
