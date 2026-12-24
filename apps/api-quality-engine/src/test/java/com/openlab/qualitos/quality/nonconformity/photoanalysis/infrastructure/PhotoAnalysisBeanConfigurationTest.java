package com.openlab.qualitos.quality.nonconformity.photoanalysis.infrastructure;

import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PhotoAnalysisBeanConfigurationTest {

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    void le_client_vient_du_contexte_ou_l_appel_est_refuse() {
        assertThatThrownBy(PhotoAnalysisBeanConfiguration::currentTenant)
                .isInstanceOf(MissingTenantContextException.class);
        UUID tenant = UUID.randomUUID();
        TenantContext.setTenantId(tenant.toString());
        assertThat(PhotoAnalysisBeanConfiguration.currentTenant()).isEqualTo(tenant);
    }
}
