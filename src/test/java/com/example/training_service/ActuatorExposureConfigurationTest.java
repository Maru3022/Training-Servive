package com.example.training_service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import java.io.IOException;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ActuatorExposureConfigurationTest {

    @Test
    void exposesOnlyHealthAndPrometheusWithoutHealthDetails() throws IOException {
        var properties = PropertiesLoaderUtils.loadProperties(
                new ClassPathResource("application.properties"));

        assertThat(properties.getProperty("management.endpoints.web.exposure.include"))
                .isEqualTo("health,prometheus");
        assertThat(properties.getProperty("management.endpoint.health.show-details"))
                .isEqualTo("never");
        assertThat(properties.getProperty("management.endpoint.health.show-components"))
                .isEqualTo("never");
        assertThat(properties.getProperty("management.endpoint.health.probes.enabled"))
                .isEqualTo("true");

        Set<String> exposedEndpoints = Set.of(
                properties.getProperty("management.endpoints.web.exposure.include").split(","));
        assertThat(exposedEndpoints).containsExactlyInAnyOrder("health", "prometheus")
                .doesNotContain("heapdump", "threaddump");
    }
}
