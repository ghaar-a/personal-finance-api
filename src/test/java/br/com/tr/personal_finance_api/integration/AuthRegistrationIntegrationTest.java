package br.com.tr.personal_finance_api.integration;

import br.com.tr.personal_finance_api.domain.entity.User;
import br.com.tr.personal_finance_api.domain.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class AuthRegistrationIntegrationTest extends BaseIntegrationTest {

    private static final String PASSWORD = "Str0ng-Pass!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Test
    @DisplayName("Registro deve gravar o e-mail normalizado e a senha com hash Argon2id")
    void shouldStoreNormalizedEmailAndHashedPassword() throws Exception {
        String email = uniqueEmail().toUpperCase(Locale.ROOT);

        mockMvc.perform(register(email, PASSWORD, "192.0.2.61"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        User saved = userRepository.findByEmail(email.toLowerCase(Locale.ROOT))
                .orElseThrow();

        assertNotEquals(PASSWORD, saved.getPasswordHash());
        assertTrue(saved.getPasswordHash().startsWith("{argon2id}$argon2id$"));
        assertTrue(userRepository.findByEmail(email).isEmpty());
    }

    @Test
    @DisplayName("Registro com e-mail já cadastrado deve retornar 409")
    void shouldRejectDuplicateEmail() throws Exception {
        String email = uniqueEmail();

        mockMvc.perform(register(email, PASSWORD, "192.0.2.62"))
                .andExpect(status().isOk());

        mockMvc.perform(register(email, PASSWORD, "192.0.2.62"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value("Email already registered"));
    }

    @Test
    @DisplayName("Registro deve tratar e-mails que diferem só na caixa como duplicados")
    void shouldRejectDuplicateEmailIgnoringCase() throws Exception {
        String email = uniqueEmail();

        mockMvc.perform(register(email, PASSWORD, "192.0.2.63"))
                .andExpect(status().isOk());

        mockMvc.perform(register(email.toUpperCase(Locale.ROOT), PASSWORD, "192.0.2.63"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    @DisplayName("Login deve aceitar o e-mail em caixa diferente da usada no registro")
    void shouldLoginWithEmailInDifferentCase() throws Exception {
        String email = uniqueEmail();

        mockMvc.perform(register(email, PASSWORD, "192.0.2.64"))
                .andExpect(status().isOk());

        mockMvc.perform(login(email.toUpperCase(Locale.ROOT), PASSWORD, "192.0.2.64"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    @DisplayName("Registro deve respeitar o rate limit por IP: 10 requisições e 429 na 11ª")
    void shouldRateLimitRegistrationPerIp() throws Exception {
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(register(uniqueEmail(), PASSWORD, "192.0.2.65"))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(register(uniqueEmail(), PASSWORD, "192.0.2.65"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("Senha acima de 72 bytes deve ser verificada por completo, sem truncamento")
    void shouldVerifyLongPasswordsInFull() throws Exception {
        String email = uniqueEmail();
        String longPassword = "L0ng-passphrase-".repeat(6);
        String sameFirstSeventyTwo = longPassword.substring(0, 72) + "x".repeat(24);

        mockMvc.perform(register(email, longPassword, "192.0.2.66"))
                .andExpect(status().isOk());

        mockMvc.perform(login(email, longPassword, "192.0.2.66"))
                .andExpect(status().isOk());

        mockMvc.perform(login(email, sameFirstSeventyTwo, "192.0.2.66"))
                .andExpect(status().isUnauthorized());
    }

    private String uniqueEmail() {
        return "reg-" + UUID.randomUUID() + "@test.local";
    }

    private MockHttpServletRequestBuilder register(
            String email,
            String password,
            String clientIp
    ) {
        return post("/api/auth/register")
                .with(fromClientIp(clientIp))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\": \"Reg Tester\", \"email\": \"" + email
                        + "\", \"password\": \"" + password + "\"}");
    }

    private MockHttpServletRequestBuilder login(
            String email,
            String password,
            String clientIp
    ) {
        return post("/api/auth/login")
                .with(fromClientIp(clientIp))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"" + email + "\", \"password\": \"" + password + "\"}");
    }
}