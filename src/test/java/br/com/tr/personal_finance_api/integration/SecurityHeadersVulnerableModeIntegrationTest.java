package br.com.tr.personal_finance_api.integration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

@AutoConfigureMockMvc
@TestPropertySource(properties = "app.security-mode=VULNERABLE")
class SecurityHeadersVulnerableModeIntegrationTest extends BaseIntegrationTest {

    private static final String CLIENT_IP = "203.0.113.101";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Modo vulnerável não deve enviar Content-Security-Policy")
    void shouldNotSendContentSecurityPolicy() throws Exception {
        mockMvc.perform(get("/api/auth/unknown").with(fromClientIp(CLIENT_IP)))
                .andExpect(header().doesNotExist("Content-Security-Policy"));
    }

    @Test
    @DisplayName("Modo vulnerável deve manter os demais headers de segurança")
    void shouldKeepTheOtherSecurityHeaders() throws Exception {
        mockMvc.perform(get("/api/auth/unknown").with(fromClientIp(CLIENT_IP)))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-XSS-Protection", "0"));
    }
}