package br.com.tr.personal_finance_api.integration;

import br.com.tr.personal_finance_api.domain.entity.Role;
import br.com.tr.personal_finance_api.domain.entity.User;
import br.com.tr.personal_finance_api.domain.repository.UserRepository;
import br.com.tr.personal_finance_api.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class ApiErrorHandlingIntegrationTest extends BaseIntegrationTest {

    private static final String CLIENT_IP = "203.0.113.83";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    private String jwt;

    @BeforeEach
    void createAuthenticatedUser() {
        User user = userRepository.save(
                User.builder()
                        .fullName("Error Handling Tester")
                        .email("errors-" + UUID.randomUUID() + "@test.com")
                        .passwordHash("unused-password-hash")
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .build()
        );

        jwt = jwtService.generateToken(user.getId(), user.getEmail());
    }

    @Test
    @DisplayName("Login com payload vazio deve retornar 400 de validação")
    void shouldRejectLoginWithEmptyPayload() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(fromClientIp(CLIENT_IP))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message", containsString("email")))
                .andExpect(jsonPath("$.message", containsString("password")));
    }

    @Test
    @DisplayName("Registro com payload inválido deve retornar 400 sem criar usuário")
    void shouldRejectInvalidRegistrationPayloads() throws Exception {
        List<String> payloads = List.of(
                """
                {"fullName": "Valid Name", "email": "not-an-email", "password": "Str0ng-Pass!"}
                """,
                """
                {"fullName": "Valid Name", "email": "short-pass@test.com", "password": "short"}
                """,
                """
                {"fullName": "", "email": "blank-name@test.com", "password": "Str0ng-Pass!"}
                """
        );

        for (String payload : payloads) {
            mockMvc.perform(post("/api/auth/register")
                            .with(fromClientIp(CLIENT_IP))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }

        assertTrue(userRepository.findByEmail("short-pass@test.com").isEmpty());
        assertTrue(userRepository.findByEmail("blank-name@test.com").isEmpty());
    }

    @Test
    @DisplayName("JSON malformado deve retornar 400 sem detalhes do parser")
    void shouldRejectMalformedJson() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(fromClientIp(CLIENT_IP))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.message").value("Malformed request body"));
    }

    @Test
    @DisplayName("Método HTTP não suportado deve retornar 405 com header Allow")
    void shouldReturnMethodNotAllowed() throws Exception {
        mockMvc.perform(get("/api/auth/login")
                        .with(fromClientIp(CLIENT_IP)))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("POST")))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    @DisplayName("Content-Type não suportado deve retornar 415")
    void shouldReturnUnsupportedMediaType() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(fromClientIp(CLIENT_IP))
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("not json"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    @DisplayName("UUID inválido na rota deve retornar 400")
    void shouldRejectInvalidUuidPathVariable() throws Exception {
        mockMvc.perform(get("/api/accounts/secure/not-a-uuid")
                        .with(fromClientIp(CLIENT_IP))
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.message").value("Invalid value for parameter: id"));
    }

    @Test
    @DisplayName("Parâmetro obrigatório ausente deve retornar 400")
    void shouldRejectMissingRequiredParameter() throws Exception {
        mockMvc.perform(get("/api/security-test")
                        .with(fromClientIp(CLIENT_IP))
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.message")
                        .value("Missing required parameter: accountNumber"));
    }

    @Test
    @DisplayName("Rota inexistente deve retornar 404")
    void shouldReturnNotFoundForUnknownRoute() throws Exception {
        mockMvc.perform(get("/api/does-not-exist")
                        .with(fromClientIp(CLIENT_IP))
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Resource not found"));
    }
}