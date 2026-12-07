package br.com.tr.personal_finance_api.integration;

import br.com.tr.personal_finance_api.domain.entity.Role;
import br.com.tr.personal_finance_api.domain.entity.User;
import br.com.tr.personal_finance_api.domain.repository.AccountRepository;
import br.com.tr.personal_finance_api.domain.repository.LoginAttemptRepository;
import br.com.tr.personal_finance_api.domain.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class AuthBruteForceTest extends BaseIntegrationTest {

    private static final String EMAIL = "bruteforce@email.com";
    private static final String CORRECT_PASSWORD = "correctPassword";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private LoginAttemptRepository loginAttemptRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setup() {
        loginAttemptRepository.deleteAll();
        accountRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.save(
                User.builder()
                        .fullName("Brute Force Target")
                        .email(EMAIL)
                        .passwordHash(passwordEncoder.encode(CORRECT_PASSWORD))
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .build()
        );
    }

    @Test
    @DisplayName("Deve retornar 401 nas primeiras 10 tentativas e 429 na 11ª por força bruta")
    void shouldReturn429WhenRateLimitExceeded() throws Exception {
        exhaustLockout(EMAIL, 1);
    }

    @Test
    @DisplayName("Conta bloqueada deve rejeitar até a senha correta")
    void shouldRejectCorrectPasswordWhileAccountIsLocked() throws Exception {
        exhaustLockout(EMAIL, 21);

        mockMvc.perform(loginRequest(EMAIL, CORRECT_PASSWORD, "192.0.2.32"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("Bloqueio de uma conta não deve afetar outra conta")
    void shouldNotLockOtherAccounts() throws Exception {
        userRepository.save(
                User.builder()
                        .fullName("Other User")
                        .email("other-user@email.com")
                        .passwordHash(passwordEncoder.encode("otherPassword"))
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .build()
        );

        exhaustLockout(EMAIL, 41);

        mockMvc.perform(loginRequest("other-user@email.com", "otherPassword", "192.0.2.52"))
                .andExpect(status().isOk());
    }

    /**
     * Sends 11 wrong-password attempts, each from a different address so the
     * per-IP rate limit does not interfere: the first 10 are rejected with 401
     * and the 11th triggers the account lockout (429).
     */
    private void exhaustLockout(String email, int firstHost) throws Exception {
        for (int attempt = 0; attempt < 11; attempt++) {
            ResultMatcher expected = attempt < 10
                    ? status().isUnauthorized()
                    : status().isTooManyRequests();

            mockMvc.perform(loginRequest(
                            email,
                            "wrongPassword123",
                            "192.0.2." + (firstHost + attempt)
                    ))
                    .andExpect(expected);
        }
    }

    private MockHttpServletRequestBuilder loginRequest(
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