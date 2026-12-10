package com.example.training_service.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.HttpRequestMethodNotSupportedException;

import java.util.Set;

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
    @Test
    void returnsMethodNotAllowedForUnsupportedHttpMethods() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/auth/register");
        HttpRequestMethodNotSupportedException exception =
                new HttpRequestMethodNotSupportedException("GET", Set.of(HttpMethod.POST));

        var response = handler.handleMethodNotSupported(exception, request);

        assertEquals(HttpStatus.METHOD_NOT_ALLOWED, response.getStatusCode());
        assertEquals(405, response.getBody().status());
        assertEquals("Method Not Allowed", response.getBody().error());
        assertEquals("The request method is not supported for this resource", response.getBody().message());
        assertEquals(Set.of(HttpMethod.POST), response.getHeaders().getAllow());
        assertEquals("/api/v1/auth/register", response.getBody().path());
    }

}
