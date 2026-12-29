package com.openlab.qualitos.quality.standards.normimport.infrastructure;

import com.openlab.qualitos.quality.common.CurrentUser;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Câblage du module : le cas d'usage est une classe simple, construite ici. */
@Configuration
public class NormImportBeanConfiguration {

    @Bean
    public NormImportService normImportService(NormImportPorts.Workbook workbook, NormImportPorts.NormRegistry registry,
                                               NormImportPorts.ImportTrail trail, Clock clock) {
        return new NormImportService(workbook, registry, trail, CurrentUser::requireUserId, clock);
    }
}
