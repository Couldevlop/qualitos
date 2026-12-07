package com.openlab.qualitos.quality.nonconformity.export.infrastructure;

import com.openlab.qualitos.quality.nonconformity.export.application.NcExportRowsPort;
import com.openlab.qualitos.quality.nonconformity.export.application.NcExportService;
import com.openlab.qualitos.quality.nonconformity.export.application.NcWorkbookPort;
import com.openlab.qualitos.quality.nonconformity.export.application.TenantProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Le câblage du module : le service d'application reste une classe simple, sans
 * annotation de cadre (§18.3). C'est ici, et seulement ici, que Spring apprend
 * à le construire.
 */
@Configuration
public class NcExportBeanConfiguration {

    @Bean
    public NcExportService ncExportService(NcExportRowsPort rows, NcWorkbookPort workbook,
                                           TenantProvider tenants) {
        return new NcExportService(rows, workbook, tenants);
    }
}
