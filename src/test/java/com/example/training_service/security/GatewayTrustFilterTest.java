package com.example.training_service.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GatewayTrustFilterTest {
    @Test
    void rejectsForgedIdentityFromDirectRequest() throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader("X-User-Role", "ADMIN");
        var response = new MockHttpServletResponse();
        new GatewayTrustFilter("gateway-secret").doFilter(request, response, new MockFilterChain());
        assertEquals(403, response.getStatus());
    }

    @Test
    void rejectsForgedIdentityWithIncorrectInternalGatewaySecret() throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader("X-User-Role", "ADMIN");
        request.addHeader(GatewayTrustFilter.SECRET_HEADER, "incorrect-gateway-secret");
        var response = new MockHttpServletResponse();

        new GatewayTrustFilter("gateway-secret").doFilter(request, response, new MockFilterChain());

        assertEquals(403, response.getStatus());
    }
}
