package com.openlab.qualitos.quality.dashboards.export.infrastructure;

import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.quality.dashboards.export.application.DashboardAnchorPort;
import com.openlab.qualitos.quality.dashboards.export.application.DashboardExportAuditPort;
import com.openlab.qualitos.quality.dashboards.export.application.DashboardExportService;
import com.openlab.qualitos.quality.dashboards.export.application.DashboardLayoutLoaderPort;
import com.openlab.qualitos.quality.dashboards.export.application.ExportTenantProvider;
import com.openlab.qualitos.quality.dashboards.export.application.ReportCoBrandingPort;
import com.openlab.qualitos.quality.dashboards.export.application.VerifyUrlBuilder;
import com.openlab.qualitos.quality.dashboards.export.domain.DashboardExportRepository;
import com.openlab.qualitos.quality.dashboards.export.domain.DashboardPdfRenderPort;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.security.SecureRandom;
import java.time.Clock;

@Configuration
public class DashboardExportBeanConfiguration {

    @Bean
    public DashboardExportService dashboardExportService(
            DashboardLayoutLoaderPort layoutLoader,
            DashboardPdfRenderPort renderer,
            HybridSignatureService signer,
            DashboardAnchorPort anchor,
            DashboardExportRepository repository,
            DashboardExportAuditPort audit,
            VerifyUrlBuilder verifyUrlBuilder,
            @Qualifier("dashboardExportTenantProvider") ExportTenantProvider tenantProvider,
            ReportCoBrandingPort coBranding,
            Clock clock) {
        return new DashboardExportService(
                layoutLoader, renderer, signer, anchor, repository, audit,
                verifyUrlBuilder, tenantProvider, coBranding, new SecureRandom(), clock);
    }

    /**
     * The partner firm's brand of a report produced in a delegated session
     * (ADR 0160), read from api-core with the same bounded client as the
     * delegation introspection.
     */
    @Bean
    public ReportCoBrandingPort reportCoBrandingPort(
            @Value("${qualitos.core.base-url:}") String coreBaseUrl,
            @Value("${qualitos.core.connect-timeout-ms:5000}") int connectTimeoutMs,
            @Value("${qualitos.core.read-timeout-ms:10000}") int readTimeoutMs,
            RestClient.Builder builder) {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(connectTimeoutMs);
        rf.setReadTimeout(readTimeoutMs);
        return new CoreReportCoBrandingAdapter(coreBaseUrl, builder.requestFactory(rf).build());
    }
}
