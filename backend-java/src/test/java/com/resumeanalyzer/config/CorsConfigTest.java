package com.resumeanalyzer.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class CorsConfigTest {

    @Test
    @DisplayName("CorsConfig reads allowed origins from JwtProperties and configures full API methods, headers, and credentials")
    void testCorsConfigurationDrivenByProperties() {
        JwtProperties properties = new JwtProperties();
        properties.setAllowedOrigins("https://app.example.com/, https://staging.example.com");

        CorsConfig corsConfig = new CorsConfig();
        CorsConfigurationSource source = corsConfig.corsConfigurationSource(properties);

        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/history");
        CorsConfiguration config = source.getCorsConfiguration(request);

        assertNotNull(config);
        assertEquals(List.of("https://app.example.com", "https://staging.example.com"), config.getAllowedOrigins());
        assertEquals(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"), config.getAllowedMethods());
        assertEquals(List.of("Authorization", "Content-Type", "Accept", "X-Requested-With"), config.getAllowedHeaders());
        assertEquals(Boolean.TRUE, config.getAllowCredentials());
        assertEquals(3600L, config.getMaxAge());

        assertEquals("https://app.example.com", config.checkOrigin("https://app.example.com"));
        assertNull(config.checkOrigin("https://evil.example.com"));
    }
}
