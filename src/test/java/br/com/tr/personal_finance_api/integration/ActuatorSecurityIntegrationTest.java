package br.com.tr.personal_finance_api.integration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class ActuatorSecurityIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Health endpoint deve ser público")
    void shouldExposeHealthWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/health").with(dedicatedClientIp()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    @DisplayName("Probe de liveness deve ser pública")
    void shouldExposeLivenessProbeWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness").with(dedicatedClientIp()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    @DisplayName("Endpoints do Actuator além do health devem exigir autenticação")
    void shouldRequireAuthenticationForNonHealthEndpoints() throws Exception {
        mockMvc.perform(get("/actuator/env").with(dedicatedClientIp()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/metrics").with(dedicatedClientIp()))
                .andExpect(status().isUnauthorized());
    }

    /**
     * The rate limiter is in-memory and keyed by IP, and the Spring context is
     * shared between test classes. A dedicated address keeps this test from
     * competing with other tests for the same bucket.
     */
    private static RequestPostProcessor dedicatedClientIp() {
        return request -> {
            request.setRemoteAddr("203.0.113.77");
            return request;
        };
    }
}