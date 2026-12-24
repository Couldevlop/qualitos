package com.openlab.qualitos.quality.nonconformity.photoanalysis.infrastructure;

import com.openlab.qualitos.quality.common.CurrentUser;
import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisService;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysisRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.UUID;

/** Câblage du module : le cas d'usage est une classe simple, construite ici. */
@Configuration
public class PhotoAnalysisBeanConfiguration {

    /** Le fil de fond ; arrêté avec le contexte, sans attendre l'IA. */
    @Bean(destroyMethod = "shutdown")
    public BackgroundPhotoAnalysisExecutor photoAnalysisExecutor() {
        return new BackgroundPhotoAnalysisExecutor();
    }

    @Bean
    public PhotoAnalysisService photoAnalysisService(PhotoAnalysisRepository analyses,
                                                     PhotoAnalysisPorts.NcPhotos photos,
                                                     PhotoAnalysisPorts.DefectReader reader,
                                                     BackgroundPhotoAnalysisExecutor photoAnalysisExecutor,
                                                     Clock clock) {
        return new PhotoAnalysisService(analyses, photos, reader, photoAnalysisExecutor,
                PhotoAnalysisBeanConfiguration::currentTenant, CurrentUser::requireUserId, clock);
    }

    static UUID currentTenant() {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        return UUID.fromString(TenantContext.getTenantId());
    }
}
