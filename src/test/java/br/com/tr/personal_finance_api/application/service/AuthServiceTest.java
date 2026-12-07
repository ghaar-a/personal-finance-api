package br.com.tr.personal_finance_api.application.service;

import br.com.tr.personal_finance_api.domain.entity.Role;
import br.com.tr.personal_finance_api.domain.entity.User;
import br.com.tr.personal_finance_api.domain.repository.UserRepository;
import br.com.tr.personal_finance_api.interfaces.dto.AuthResponse;
import br.com.tr.personal_finance_api.interfaces.dto.LoginRequest;
import br.com.tr.personal_finance_api.interfaces.dto.RegisterRequest;
import br.com.tr.personal_finance_api.interfaces.exception.ConflictException;
import br.com.tr.personal_finance_api.interfaces.exception.TooManyRequestsException;
import br.com.tr.personal_finance_api.interfaces.exception.UnauthorizedException;
import br.com.tr.personal_finance_api.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private LoginAttemptService loginAttemptService;

    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private AuthService authService;

    private UUID userId;
    private User user;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();

        user = User.builder()
                .id(userId)
                .fullName("Test User")
                .email("user@example.com")
                .passwordHash("encoded-password")
                .role(Role.ROLE_USER)
                .enabled(true)
                .build();
    }

    // ===== Registration =====

    @Test
    void shouldRegisterUserAndReturnGeneratedToken() {
        RegisterRequest request = new RegisterRequest(
                "Test User",
                "user@example.com",
                "plain-password"
        );

        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.empty());

        when(passwordEncoder.encode("plain-password"))
                .thenReturn("encoded-password");

        when(userRepository.save(any(User.class)))
                .thenAnswer(invocation -> {
                    User savedUser = invocation.getArgument(0);
                    savedUser.setId(userId);
                    return savedUser;
                });

        when(jwtService.generateToken(userId, "user@example.com"))
                .thenReturn("generated-token");

        AuthResponse response = authService.register(request);

        assertEquals("generated-token", response.token());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());

        User savedUser = userCaptor.getValue();

        assertEquals("Test User", savedUser.getFullName());
        assertEquals("user@example.com", savedUser.getEmail());
        assertEquals("encoded-password", savedUser.getPasswordHash());
        assertEquals(Role.ROLE_USER, savedUser.getRole());
        assertTrue(savedUser.getEnabled());

        verify(passwordEncoder).encode("plain-password");
        verify(jwtService).generateToken(userId, "user@example.com");
    }

    @Test
    void shouldNormalizeEmailWhenRegistering() {
        RegisterRequest request = new RegisterRequest(
                "Test User",
                "  User@Example.COM ",
                "plain-password"
        );

        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.empty());

        when(passwordEncoder.encode("plain-password"))
                .thenReturn("encoded-password");

        when(userRepository.save(any(User.class)))
                .thenAnswer(invocation -> {
                    User savedUser = invocation.getArgument(0);
                    savedUser.setId(userId);
                    return savedUser;
                });

        when(jwtService.generateToken(userId, "user@example.com"))
                .thenReturn("generated-token");

        authService.register(request);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());

        assertEquals("user@example.com", userCaptor.getValue().getEmail());
    }

    @Test
    void shouldRejectRegistrationWhenEmailIsAlreadyRegistered() {
        RegisterRequest request = new RegisterRequest(
                "Test User",
                "user@example.com",
                "plain-password"
        );

        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(user));

        ConflictException exception = assertThrows(
                ConflictException.class,
                () -> authService.register(request)
        );

        assertEquals("Email already registered", exception.getMessage());

        verify(userRepository, never()).save(any(User.class));
        verifyNoInteractions(passwordEncoder, jwtService);
    }

    @Test
    void shouldRejectRegistrationWhenEmailIsTakenConcurrently() {
        RegisterRequest request = new RegisterRequest(
                "Test User",
                "user@example.com",
                "plain-password"
        );

        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.empty());

        when(passwordEncoder.encode("plain-password"))
                .thenReturn("encoded-password");

        when(userRepository.save(any(User.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        assertThrows(
                ConflictException.class,
                () -> authService.register(request)
        );

        verifyNoInteractions(jwtService);
    }

    // ===== Successful login =====

    @Test
    void shouldLoginSuccessfullyUsingRemoteAddress() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.25");

        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches("correct-password", "encoded-password"))
                .thenReturn(true);

        when(jwtService.generateToken(userId, "user@example.com"))
                .thenReturn("valid-token");

        AuthResponse response = authService.login(
                new LoginRequest("user@example.com", "correct-password"),
                request
        );

        assertEquals("valid-token", response.token());

        verify(loginAttemptService).recordSuccess(
                "user@example.com",
                "198.51.100.25"
        );
        verify(loginAttemptService, never()).recordFailure(anyString(), anyString());
        verify(auditLogService, never()).logFailedLogin(anyString(), anyString());
        verify(auditLogService, never()).logBlockedLogin(anyString(), anyString());
        verify(jwtService).generateToken(userId, "user@example.com");
    }

    @Test
    void shouldIgnoreForwardedForHeaderWhenResolvingClientIp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.30");
        request.addHeader("X-Forwarded-For", "203.0.113.10, 10.0.0.1");

        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches("correct-password", "encoded-password"))
                .thenReturn(true);

        when(jwtService.generateToken(userId, "user@example.com"))
                .thenReturn("valid-token");

        authService.login(
                new LoginRequest("user@example.com", "correct-password"),
                request
        );

        verify(loginAttemptService).recordSuccess(
                "user@example.com",
                "198.51.100.30"
        );
    }

    @Test
    void shouldNormalizeEmailWhenLoggingIn() {
        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches("correct-password", "encoded-password"))
                .thenReturn(true);

        when(jwtService.generateToken(userId, "user@example.com"))
                .thenReturn("valid-token");

        AuthResponse response = authService.login(
                new LoginRequest("  User@Example.COM ", "correct-password"),
                null
        );

        assertEquals("valid-token", response.token());

        verify(loginAttemptService).recordSuccess("user@example.com", "unknown");
    }

    @Test
    void shouldUseUnknownIpWhenRequestIsNotAvailable() {
        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches("wrong-password", "encoded-password"))
                .thenReturn(false);

        assertThrows(
                UnauthorizedException.class,
                () -> authService.login(
                        new LoginRequest("user@example.com", "wrong-password"),
                        null
                )
        );

        verify(loginAttemptService).recordFailure("user@example.com", "unknown");
        verify(auditLogService).logFailedLogin("user@example.com", "unknown");
    }

    // ===== Password hash upgrade =====

    @Test
    void shouldUpgradePasswordHashAfterSuccessfulLogin() {
        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches("correct-password", "encoded-password"))
                .thenReturn(true);

        when(passwordEncoder.upgradeEncoding("encoded-password"))
                .thenReturn(true);

        when(passwordEncoder.encode("correct-password"))
                .thenReturn("{argon2id}new-hash");

        when(jwtService.generateToken(userId, "user@example.com"))
                .thenReturn("valid-token");

        AuthResponse response = authService.login(
                new LoginRequest("user@example.com", "correct-password"),
                null
        );

        assertEquals("valid-token", response.token());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());

        assertEquals("{argon2id}new-hash", userCaptor.getValue().getPasswordHash());
    }

    @Test
    void shouldNotUpgradePasswordHashWhenItIsUpToDate() {
        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches("correct-password", "encoded-password"))
                .thenReturn(true);

        when(passwordEncoder.upgradeEncoding("encoded-password"))
                .thenReturn(false);

        when(jwtService.generateToken(userId, "user@example.com"))
                .thenReturn("valid-token");

        authService.login(
                new LoginRequest("user@example.com", "correct-password"),
                null
        );

        verify(userRepository, never()).save(any(User.class));
        verify(passwordEncoder, never()).encode(anyString());
        assertEquals("encoded-password", user.getPasswordHash());
    }

    @Test
    void shouldStillLoginWhenPasswordHashUpgradeFails() {
        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches("correct-password", "encoded-password"))
                .thenReturn(true);

        when(passwordEncoder.upgradeEncoding("encoded-password"))
                .thenReturn(true);

        when(passwordEncoder.encode("correct-password"))
                .thenReturn("{argon2id}new-hash");

        when(userRepository.save(any(User.class)))
                .thenThrow(new RuntimeException("database unavailable"));

        when(jwtService.generateToken(userId, "user@example.com"))
                .thenReturn("valid-token");

        AuthResponse response = authService.login(
                new LoginRequest("user@example.com", "correct-password"),
                null
        );

        assertEquals("valid-token", response.token());
    }

    // ===== Rejected logins =====

    @Test
    void shouldRejectLoginWhenAccountIsDisabled() {
        user.setEnabled(false);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.30");

        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches("correct-password", "encoded-password"))
                .thenReturn(true);

        UnauthorizedException exception = assertThrows(
                UnauthorizedException.class,
                () -> authService.login(
                        new LoginRequest("user@example.com", "correct-password"),
                        request
                )
        );

        assertEquals("Invalid credentials", exception.getMessage());

        verify(loginAttemptService).recordFailure(
                "user@example.com",
                "192.0.2.30"
        );
        verify(auditLogService).logFailedLogin(
                "user@example.com",
                "192.0.2.30"
        );
        verify(loginAttemptService, times(2)).isBlocked("user@example.com");

        verify(loginAttemptService, never()).recordSuccess(anyString(), anyString());
        verify(jwtService, never()).generateToken(any(), anyString());
    }

    @Test
    void shouldRejectLoginWhenAccountEnabledStateIsNull() {
        user.setEnabled(null);

        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches("correct-password", "encoded-password"))
                .thenReturn(true);

        assertThrows(
                UnauthorizedException.class,
                () -> authService.login(
                        new LoginRequest("user@example.com", "correct-password"),
                        null
                )
        );

        verify(loginAttemptService).recordFailure("user@example.com", "unknown");
        verify(auditLogService).logFailedLogin("user@example.com", "unknown");
        verify(loginAttemptService, never()).recordSuccess(anyString(), anyString());
        verify(jwtService, never()).generateToken(any(), anyString());
    }

    @Test
    void shouldRejectLoginWhenEmailIsNull() {
        LoginRequest loginRequest = new LoginRequest(null, "password");

        assertThrows(
                UnauthorizedException.class,
                () -> authService.login(loginRequest, null)
        );

        verifyNoInteractions(
                userRepository,
                loginAttemptService,
                auditLogService,
                passwordEncoder,
                jwtService
        );
    }

    @Test
    void shouldRejectLoginWhenEmailIsBlank() {
        LoginRequest loginRequest = new LoginRequest("   ", "password");

        assertThrows(
                UnauthorizedException.class,
                () -> authService.login(loginRequest, null)
        );

        verifyNoInteractions(
                userRepository,
                loginAttemptService,
                auditLogService,
                passwordEncoder,
                jwtService
        );
    }

    @Test
    void shouldRejectLoginWhenPasswordIsNull() {
        LoginRequest loginRequest = new LoginRequest("user@example.com", null);

        assertThrows(
                UnauthorizedException.class,
                () -> authService.login(loginRequest, null)
        );

        verifyNoInteractions(
                userRepository,
                loginAttemptService,
                auditLogService,
                passwordEncoder,
                jwtService
        );
    }

    @Test
    void shouldRejectLoginWhenPasswordIsBlank() {
        LoginRequest loginRequest = new LoginRequest("user@example.com", "   ");

        assertThrows(
                UnauthorizedException.class,
                () -> authService.login(loginRequest, null)
        );

        verifyNoInteractions(
                userRepository,
                loginAttemptService,
                auditLogService,
                passwordEncoder,
                jwtService
        );
    }

    @Test
    void shouldRecordFailureWhenUserDoesNotExist() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.15");

        when(userRepository.findByEmail("unknown@example.com"))
                .thenReturn(Optional.empty());

        when(passwordEncoder.encode(anyString()))
                .thenReturn("equalization-hash");

        assertThrows(
                UnauthorizedException.class,
                () -> authService.login(
                        new LoginRequest("unknown@example.com", "password"),
                        request
                )
        );

        // A password verification still happens, against a hash created by the
        // current encoder, to equalize the response time.
        verify(passwordEncoder).matches("password", "equalization-hash");

        verify(loginAttemptService).recordFailure(
                "unknown@example.com",
                "192.0.2.15"
        );
        verify(auditLogService).logFailedLogin(
                "unknown@example.com",
                "192.0.2.15"
        );
        verify(loginAttemptService, times(2)).isBlocked("unknown@example.com");

        verifyNoInteractions(jwtService);
    }

    @Test
    void shouldCreateTheTimingEqualizationHashOnlyOnce() {
        when(userRepository.findByEmail("unknown@example.com"))
                .thenReturn(Optional.empty());

        when(passwordEncoder.encode(anyString()))
                .thenReturn("equalization-hash");

        for (int attempt = 0; attempt < 3; attempt++) {
            assertThrows(
                    UnauthorizedException.class,
                    () -> authService.login(
                            new LoginRequest("unknown@example.com", "password"),
                            null
                    )
            );
        }

        verify(passwordEncoder, times(1)).encode(anyString());
        verify(passwordEncoder, times(3)).matches("password", "equalization-hash");
    }

    @Test
    void shouldRecordFailureWhenPasswordIsIncorrect() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.20");

        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches("wrong-password", "encoded-password"))
                .thenReturn(false);

        assertThrows(
                UnauthorizedException.class,
                () -> authService.login(
                        new LoginRequest("user@example.com", "wrong-password"),
                        request
                )
        );

        verify(loginAttemptService).recordFailure(
                "user@example.com",
                "192.0.2.20"
        );
        verify(auditLogService).logFailedLogin(
                "user@example.com",
                "192.0.2.20"
        );
        verify(loginAttemptService, times(2)).isBlocked("user@example.com");

        verify(passwordEncoder, never()).upgradeEncoding(anyString());
        verify(jwtService, never()).generateToken(any(), anyString());
    }

    // ===== Lockout =====

    @Test
    void shouldThrowTooManyRequestsWhenUnknownUserIsBlocked() {
        when(userRepository.findByEmail("unknown@example.com"))
                .thenReturn(Optional.empty());

        // not blocked before the attempt, blocked once the failure is recorded
        when(loginAttemptService.isBlocked("unknown@example.com"))
                .thenReturn(false, true);

        assertThrows(
                TooManyRequestsException.class,
                () -> authService.login(
                        new LoginRequest("unknown@example.com", "password"),
                        null
                )
        );

        verify(loginAttemptService).recordFailure(
                "unknown@example.com",
                "unknown"
        );
        verify(auditLogService).logFailedLogin(
                "unknown@example.com",
                "unknown"
        );
        verify(auditLogService).logBlockedLogin(
                "unknown@example.com",
                "unknown"
        );
    }

    @Test
    void shouldThrowTooManyRequestsWhenPasswordFailureCausesBlock() {
        when(userRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.matches("wrong-password", "encoded-password"))
                .thenReturn(false);

        when(loginAttemptService.isBlocked("user@example.com"))
                .thenReturn(false, true);

        assertThrows(
                TooManyRequestsException.class,
                () -> authService.login(
                        new LoginRequest("user@example.com", "wrong-password"),
                        null
                )
        );

        verify(loginAttemptService).recordFailure(
                "user@example.com",
                "unknown"
        );
        verify(auditLogService).logFailedLogin(
                "user@example.com",
                "unknown"
        );
        verify(auditLogService).logBlockedLogin(
                "user@example.com",
                "unknown"
        );
    }

    @Test
    void shouldRejectCorrectPasswordWhileAccountIsLocked() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.40");

        when(loginAttemptService.isBlocked("user@example.com"))
                .thenReturn(true);

        assertThrows(
                TooManyRequestsException.class,
                () -> authService.login(
                        new LoginRequest("user@example.com", "correct-password"),
                        request
                )
        );

        verify(auditLogService).logBlockedLogin(
                "user@example.com",
                "192.0.2.40"
        );

        // The password is never verified and no token is issued while locked.
        verifyNoInteractions(userRepository, passwordEncoder, jwtService);
        verify(loginAttemptService, never()).recordSuccess(anyString(), anyString());
        verify(loginAttemptService, never()).recordFailure(anyString(), anyString());
    }
}