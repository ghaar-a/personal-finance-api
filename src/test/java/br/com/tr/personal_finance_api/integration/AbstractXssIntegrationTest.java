package br.com.tr.personal_finance_api.integration;

import br.com.tr.personal_finance_api.domain.entity.Role;
import br.com.tr.personal_finance_api.domain.entity.User;
import br.com.tr.personal_finance_api.domain.repository.UserRepository;
import br.com.tr.personal_finance_api.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;

abstract class AbstractXssIntegrationTest extends BaseIntegrationTest {

    protected static final String XSS_PAYLOAD =
            "<script>alert('xss')</script>"
                    + "<b>safe</b>"
                    + "<img src=x onerror=alert(1)>";

    private static final String CLIENT_IP = "203.0.113.81";

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    protected String jwt;

    @BeforeEach
    void createAuthenticatedUser() {
        User user = userRepository.save(
                User.builder()
                        .fullName("XSS Tester")
                        .email("xss-" + UUID.randomUUID() + "@test.com")
                        .passwordHash("unused-password-hash")
                        .role(Role.ROLE_USER)
                        .enabled(true)
                        .build()
        );

        jwt = jwtService.generateToken(user.getId(), user.getEmail());
    }

    protected RequestPostProcessor testClient() {
        return fromClientIp(CLIENT_IP);
    }
}