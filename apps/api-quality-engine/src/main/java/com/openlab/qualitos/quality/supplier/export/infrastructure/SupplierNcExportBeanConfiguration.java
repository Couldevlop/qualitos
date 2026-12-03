package com.openlab.qualitos.quality.supplier.export.infrastructure;

import com.openlab.qualitos.quality.supplier.export.application.SupplierNcExportRowsPort;
import com.openlab.qualitos.quality.supplier.export.application.SupplierNcExportService;
import com.openlab.qualitos.quality.supplier.export.application.SupplierNcWorkbookPort;
import com.openlab.qualitos.quality.supplier.export.application.SupplierTenantProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Le câblage, ici et non par annotation sur le service.
 *
 * <p>Le service d'application reste une classe simple, sans {@code @Service} :
 * c'est ce qui permet de le vérifier avec des ports simulés, sans démarrer
 * Spring (§18.3 #5).
 */
@Configuration
public class SupplierNcExportBeanConfiguration {

    @Bean
    public SupplierNcExportService supplierNcExportService(
            SupplierNcExportRowsPort rows, SupplierNcWorkbookPort workbook,
            SupplierTenantProvider tenants) {
        return new SupplierNcExportService(rows, workbook, tenants);
    }
}
