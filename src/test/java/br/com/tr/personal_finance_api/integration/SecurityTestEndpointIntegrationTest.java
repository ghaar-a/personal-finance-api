package br.com.tr.personal_finance_api.integration;

import br.com.tr.personal_finance_api.domain.entity.Account;
import br.com.tr.personal_finance_api.domain.entity.AccountStatus;
import br.com.tr.personal_finance_api.domain.entity.Role;
import br.com.tr.personal_finance_api.domain.entity.User;
import br.com.tr.personal_finance_api.domain.repository.AccountRepository;
import br.com.tr.personal_finance_api.domain.repository.UserRepository;
import br.com.tr.personal_finance_api.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class SecurityTestEndpointIntegrationTest extends BaseIntegrationTest {

    private static final String CLIENT_IP = "203.0.113.82";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private JwtService jwtService;

    private String ownerAccountNumber;
    private String ownerJwt;
    private String otherUserJwt;

    @BeforeEach
    void setUp() {
        User owner = createUser("owner");
        User otherUser = createUser("other");

        ownerAccountNumber = "SEC-" + UUID.randomUUID().toString().substring(0, 8);

        accountRepository.save(
                Account.builder()
                        .accountNumber(ownerAccountNumber)
                        .balance(new BigDecimal("500.00"))
                        .currency("BRL")
                        .status(AccountStatus.ACTIVE)
                        .user(owner)
                        .build()
        );

        ownerJwt = jwtService.generateToken(owner.getId(), owner.getEmail());
        otherUserJwt = jwtService.generateToken(otherUser.getId(), otherUser.getEmail());
    }

    @Test
    @DisplayName("Dono deve consultar a própria conta sem receber campos internos")
    void ownerShouldReadOwnAccountWithoutInternalFields() throws Exception {
        mockMvc.perform(get("/api/security-test")
                        .with(fromClientIp(CLIENT_IP))
                        .header("Authorization", "Bearer " + ownerJwt)
                        .param("accountNumber", ownerAccountNumber))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].account_number").value(ownerAccountNumber))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].user_id").doesNotExist());
    }

    @Test
    @DisplayName("Usuário não deve consultar a conta de outro usuário")
    void otherUserShouldNotReadAccountOwnedBySomeoneElse() throws Exception {
        mockMvc.perform(get("/api/security-test")
                        .with(fromClientIp(CLIENT_IP))
                        .header("Authorization", "Bearer " + otherUserJwt)
                        .param("accountNumber", ownerAccountNumber))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    @DisplayName("Payload de SQL injection não deve retornar contas de outros usuários")
    void sqlInjectionPayloadShouldNotExposeOtherUsersAccounts() throws Exception {
        mockMvc.perform(get("/api/security-test")
                        .with(fromClientIp(CLIENT_IP))
                        .header("Authorization", "Bearer " + otherUserJwt)
                        .param("accountNumber", "' OR '1'='1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    private User createUser(String prefix) {
        return userRepository.save(
                User.builder()
                        .fullName("Security Test " + prefix)
                        .email(prefix + "-" + UUID.randomUUID() + "@test.com")
                        .passwordHash("unused-password-hash")
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .build()
        );
    }
}