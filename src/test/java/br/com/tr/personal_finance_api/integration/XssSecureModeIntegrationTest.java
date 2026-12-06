package br.com.tr.personal_finance_api.integration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class XssSecureModeIntegrationTest extends AbstractXssIntegrationTest {

    @Test
    @DisplayName("Endpoint seguro deve sanitizar HTML refletido")
    void secureReflectedXssShouldSanitizeInput() throws Exception {
        MvcResult result = mockMvc.perform(
                        get("/api/xss/reflect/secure")
                                .with(testClient())
                                .header("Authorization", "Bearer " + jwt)
                                .param("input", XSS_PAYLOAD))
                .andExpect(status().isOk())
                .andReturn();

        assertSanitized(result.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("Endpoint seguro deve sanitizar conteúdo armazenado")
    void secureStoredXssShouldSanitizeInput() throws Exception {
        MvcResult result = mockMvc.perform(
                        post("/api/xss/store/secure")
                                .with(testClient())
                                .header("Authorization", "Bearer " + jwt)
                                .contentType(MediaType.TEXT_PLAIN)
                                .content(XSS_PAYLOAD))
                .andExpect(status().isOk())
                .andReturn();

        assertSanitized(result.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("Modo seguro deve bloquear o endpoint vulnerável de XSS refletido")
    void secureModeShouldBlockVulnerableReflectedEndpoint() throws Exception {
        mockMvc.perform(
                        get("/api/xss/reflect/vulnerable")
                                .with(testClient())
                                .header("Authorization", "Bearer " + jwt)
                                .param("input", XSS_PAYLOAD))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("Modo seguro deve bloquear o endpoint vulnerável de XSS armazenado")
    void secureModeShouldBlockVulnerableStoredEndpoint() throws Exception {
        mockMvc.perform(
                        post("/api/xss/store/vulnerable")
                                .with(testClient())
                                .header("Authorization", "Bearer " + jwt)
                                .contentType(MediaType.TEXT_PLAIN)
                                .content(XSS_PAYLOAD))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private void assertSanitized(String response) {
        assertTrue(!response.contains("<script"));
        assertTrue(!response.contains("onerror"));
        assertTrue(!response.contains("<img"));
        assertTrue(response.contains("<b>safe</b>"));
    }
}