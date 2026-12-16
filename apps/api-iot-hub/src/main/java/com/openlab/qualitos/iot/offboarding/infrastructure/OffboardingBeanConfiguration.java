package com.openlab.qualitos.iot.offboarding.infrastructure;

import com.openlab.qualitos.iot.offboarding.application.IotOffboardingService;
import com.openlab.qualitos.iot.offboarding.application.IotTenantDataPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/** Câblage de la fin de contrat côté hub IoT : le service reste une classe simple. */
@Configuration
public class OffboardingBeanConfiguration {

    @Bean
    public IotTenantDataPort iotTenantDataPort(DataSource dataSource) {
        return new JdbcIotTenantData(dataSource);
    }

    @Bean
    public IotOffboardingService iotOffboardingService(IotTenantDataPort data) {
        return new IotOffboardingService(data);
    }
}
