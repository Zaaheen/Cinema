package com.cinema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cinema.config.CorsProperties;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.cors.CorsConfigurationSource;

@SpringBootTest(properties = {
        "app.cors.allowed-origins=http://localhost:5173,http://127.0.0.1:5173,https://configured.trycloudflare.com",
        "app.jwt.refresh-cookie-secure=true"
})
@ActiveProfiles("test")
class TunnelCorsTests {

    private static final List<String> ALLOWED_ORIGINS = List.of(
            "http://localhost:5173", "http://127.0.0.1:5173", "https://configured.trycloudflare.com");

    @Autowired private WebApplicationContext context;
    @Autowired private FilterChainProxy springSecurityFilterChain;
    @Autowired private CorsProperties corsProperties;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
    }

    @Test
    void commaSeparatedOriginsAllowBothLocalAndExactTunnelHost() throws Exception {
        CorsConfigurationSource source = context.getBean("corsConfigurationSource", CorsConfigurationSource.class);
        assertEquals(ALLOWED_ORIGINS,
                source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/v1/auth/csrf"))
                        .getAllowedOrigins());
        assertEquals(ALLOWED_ORIGINS, corsProperties.getAllowedOrigins());
        for (String origin : ALLOWED_ORIGINS) {
            mockMvc.perform(get("/api/v1/auth/csrf").header("Origin", origin))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", origin))
                    .andExpect(header().string("Access-Control-Allow-Credentials", "true"))
                    .andExpect(cookie().exists("XSRF-TOKEN"));
        }
    }

    @Test
    void tunnelPreflightAllowsCsrfAndAuthorizationHeaders() throws Exception {
        var response = mockMvc.perform(options("/api/v1/auth/refresh")
                        .header("Origin", ALLOWED_ORIGINS.get(2))
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "X-XSRF-TOKEN,Content-Type,Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGINS.get(2)))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"))
                .andReturn().getResponse();
        String allowedHeaders = response.getHeader("Access-Control-Allow-Headers");
        assertTrue(allowedHeaders != null && allowedHeaders.toLowerCase().contains("x-xsrf-token"));
        assertTrue(allowedHeaders.toLowerCase().contains("authorization"));
    }

    @Test
    void otherTunnelHostIsRejectedAndCsrfRemainsRequired() throws Exception {
        assertFalse(corsProperties.getAllowedOrigins().contains("*"));
        mockMvc.perform(get("/api/v1/auth/csrf")
                        .header("Origin", "https://other.trycloudflare.com"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Origin", ALLOWED_ORIGINS.get(2)))
                .andExpect(status().isForbidden());
    }
}
