package br.com.tr.personal_finance_api.integration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@TestPropertySource(properties = "app.security-mode=VULNERABLE")
class XssVulnerableModeIntegrationTest extends AbstractXssIntegrationTest {

    @Test
    @DisplayName("Modo vulnerável deve refletir HTML sem sanitização")
    void vulnerableReflectedXssShouldReturnRawInput() throws Exception {
        mockMvc.perform(get("/api/xss/reflect/vulnerable")
                        .with(testClient())
                        .header("Authorization", "Bearer " + jwt)
                        .param("input", XSS_PAYLOAD))
                .andExpect(status().isOk())
                .andExpect(content().string(XSS_PAYLOAD));
    }

    @Test
    @DisplayName("Modo vulnerável deve retornar conteúdo armazenado sem sanitização")
    void vulnerableStoredXssShouldReturnRawInput() throws Exception {
        mockMvc.perform(post("/api/xss/store/vulnerable")
                        .with(testClient())
                        .with(csrf())
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(XSS_PAYLOAD))
                .andExpect(status().isOk())
                .andExpect(content().string(XSS_PAYLOAD));
    }

    @Test
    @DisplayName("Modo vulnerável deve servir o HTML refletido sem CSP, permitindo a execução do script")
    void vulnerableModeShouldServeHtmlWithoutContentSecurityPolicy() throws Exception {
        mockMvc.perform(get("/api/xss/reflect/vulnerable")
                        .with(testClient())
                        .header("Authorization", "Bearer " + jwt)
                        .param("input", XSS_PAYLOAD))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/html;charset=UTF-8"))
                .andExpect(header().doesNotExist("Content-Security-Policy"));
    }
}