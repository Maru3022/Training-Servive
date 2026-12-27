package com.example.training_service.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EurekaRegistrationConfigurationTest {

    // Regression guard for service registration and Eureka health metadata.

    @Test
    void enablesEurekaRegistrationAndHealthReportingByDefault() throws IOException {
        Properties properties = new Properties();
        try (var input = new ClassPathResource("application.properties").getInputStream()) {
            properties.load(input);
        }

        assertEquals("${EUREKA_CLIENT_REGISTER_WITH_EUREKA:true}", properties.getProperty("eureka.client.register-with-eureka"));
        assertEquals("${EUREKA_CLIENT_FETCH_REGISTRY:true}", properties.getProperty("eureka.client.fetch-registry"));
        assertEquals("true", properties.getProperty("eureka.client.healthcheck.enabled"));
        assertEquals("true", properties.getProperty("eureka.instance.prefer-ip-address"));
        assertEquals("/actuator/health", properties.getProperty("eureka.instance.health-check-url-path"));
        assertEquals("/actuator/info", properties.getProperty("eureka.instance.status-page-url-path"));
    }
}
