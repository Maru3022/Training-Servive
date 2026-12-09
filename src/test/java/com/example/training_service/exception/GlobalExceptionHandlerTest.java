package com.example.training_service.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void returnsNotFoundForUnmappedResourcesWithoutExposingFrameworkDetails() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/env");
        NoResourceFoundException exception =
                new NoResourceFoundException(HttpMethod.GET, "/actuator/env", "/actuator/env");

        var response = handler.handleNoResourceFound(exception, request);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals(404, response.getBody().status());
        assertEquals("Not Found", response.getBody().error());
        assertEquals("The requested resource was not found", response.getBody().message());
        assertEquals("/actuator/env", response.getBody().path());
        assertFalse(response.getBody().message().contains("No static resource"));
    }
}
