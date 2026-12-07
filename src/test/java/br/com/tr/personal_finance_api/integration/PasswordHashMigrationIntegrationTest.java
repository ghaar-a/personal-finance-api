package br.com.tr.personal_finance_api.integration;

import br.com.tr.personal_finance_api.domain.entity.Role;
import br.com.tr.personal_finance_api.domain.entity.User;
import br.com.tr.personal_finance_api.domain.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class PasswordHashMigrationIntegrationTest extends BaseIntegrationTest {

    private static final String PASSWORD = "legacy-Passw0rd!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Test
    @DisplayName("Usuário com hash BCrypt legado deve logar e ter o hash migrado para Argon2id")
    void shouldUpgradeLegacyBcryptHashOnSuccessfulLogin() throws Exception {
        String email = createUserWithLegacyHash();

        mockMvc.perform(login(email, PASSWORD, "192.0.2.71"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        String upgradedHash = storedHash(email);
        assertTrue(upgradedHash.startsWith("{argon2id}$argon2id$"));

        // the migrated hash keeps authenticating the same password
        mockMvc.perform(login(email, PASSWORD, "192.0.2.71"))
                .andExpect(status().isOk());

        assertEquals(upgradedHash, storedHash(email));
    }

    @Test
    @DisplayName("Login com senha errada não deve alterar o hash legado")
    void shouldKeepLegacyHashWhenLoginFails() throws Exception {
        String email = createUserWithLegacyHash();
        String legacyHash = storedHash(email);

        mockMvc.perform(login(email, "wrong-Passw0rd!", "192.0.2.72"))
                .andExpect(status().isUnauthorized());

        assertEquals(legacyHash, storedHash(email));
        assertTrue(legacyHash.startsWith("$2"));
    }

    private String createUserWithLegacyHash() {
        String email = "legacy-" + UUID.randomUUID() + "@test.local";

        userRepository.save(
                User.builder()
                        .fullName("Legacy User")
                        .email(email)
                        .passwordHash(new BCryptPasswordEncoder().encode(PASSWORD))
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .build()
        );

        return email;
    }

    private String storedHash(String email) {
        return userRepository.findByEmail(email).orElseThrow().getPasswordHash();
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