package com.example.training_service.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

class DatabasePasswordConfigurationTest {

    @Test
    void requiresDatabasePasswordFromEnvironmentWithoutFallback() throws IOException {
        var properties = PropertiesLoaderUtils.loadProperties(
                new ClassPathResource("application.properties"));

        assertThat(properties.getProperty("spring.datasource.password"))
                .isEqualTo("${SPRING_DATASOURCE_PASSWORD}");
    }
}
