package com.workora.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.workora.common.config.WorkoraProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RateLimitFilterTest {

    @Test
    void authEndpointsAreLimitedPerAddressAndPath() throws Exception {
        WorkoraProperties properties = new WorkoraProperties();
        properties.getRateLimit().setAuthRequestsPerMinute(2);
        RateLimitFilter filter = new RateLimitFilter(properties, new ObjectMapper());

        assertEquals(200, invoke(filter, "/api/v1/auth/login").getStatus());
        assertEquals(200, invoke(filter, "/api/v1/auth/login").getStatus());
        MockHttpServletResponse blocked = invoke(filter, "/api/v1/auth/login");
        assertEquals(429, blocked.getStatus());
        assertEquals(200, invoke(filter, "/api/v1/company").getStatus());
    }

    private MockHttpServletResponse invoke(RateLimitFilter filter, String path) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setRemoteAddr("203.0.113.10");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
