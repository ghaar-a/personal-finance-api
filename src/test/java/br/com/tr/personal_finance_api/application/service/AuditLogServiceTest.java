package br.com.tr.personal_finance_api.application.service;

import br.com.tr.personal_finance_api.domain.entity.AuditLog;
import br.com.tr.personal_finance_api.domain.repository.AuditLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private AuditLogService auditLogService;

    @BeforeEach
    void setUp() {
        auditLogService = new AuditLogService(auditLogRepository, jsonMapper);
    }

    // ===== Persisted events =====

    @Test
    void shouldPersistFailedLoginEvent() {
        auditLogService.logFailedLogin("user@example.com", "192.0.2.10");

        AuditLog entry = savedEntry();

        assertEquals("AUTH", entry.getEntityName());
        assertEquals("FAILED_LOGIN", entry.getAction());
        assertNull(entry.getEntityId());
        assertNull(entry.getChangedBy());
        assertNull(entry.getOldValue());
        assertNotNull(entry.getChangedAt());

        JsonNode details = jsonMapper.readTree(entry.getNewValue());

        assertEquals("user@example.com", details.get("email").asString());
        assertEquals("192.0.2.10", details.get("ip").asString());
    }

    @Test
    void shouldPersistBlockedLoginEvent() {
        auditLogService.logBlockedLogin("user@example.com", "192.0.2.20");

        AuditLog entry = savedEntry();

        assertEquals("AUTH", entry.getEntityName());
        assertEquals("BLOCKED_LOGIN", entry.getAction());
        assertNull(entry.getOldValue());
        assertNotNull(entry.getChangedAt());

        JsonNode details = jsonMapper.readTree(entry.getNewValue());

        assertEquals("user@example.com", details.get("email").asString());
        assertEquals("192.0.2.20", details.get("ip").asString());
    }

    @Test
    void shouldPersistUnauthorizedAccessEvent() {
        UUID userId = UUID.randomUUID();
        UUID resourceId = UUID.randomUUID();

        auditLogService.logUnauthorizedAccess(userId, resourceId);

        AuditLog entry = savedEntry();

        assertEquals("ACCOUNT", entry.getEntityName());
        assertEquals("UNAUTHORIZED_ACCESS", entry.getAction());
        assertEquals(resourceId, entry.getEntityId());
        assertEquals(userId, entry.getChangedBy());
        assertNull(entry.getOldValue());
        assertNull(entry.getNewValue());
        assertNotNull(entry.getChangedAt());
    }

    @Test
    void shouldPersistCsrfAttemptEvent() {
        auditLogService.logCsrfAttempt("198.51.100.7", "/api/csrf/transfer", "POST");

        AuditLog entry = savedEntry();

        assertEquals("SECURITY", entry.getEntityName());
        assertEquals("CSRF_ATTEMPT", entry.getAction());
        assertNull(entry.getOldValue());
        assertNotNull(entry.getChangedAt());

        JsonNode details = jsonMapper.readTree(entry.getNewValue());

        assertEquals("198.51.100.7", details.get("ip").asString());
        assertEquals("/api/csrf/transfer", details.get("path").asString());
        assertEquals("POST", details.get("method").asString());
    }

    // ===== JSON details =====

    @Test
    void shouldEscapeSpecialCharactersInTheJsonDetails() {
        String hostile = "a\"b\\c\n@example.com";

        auditLogService.logFailedLogin(hostile, "192.0.2.30");

        JsonNode details = jsonMapper.readTree(savedEntry().getNewValue());

        assertEquals(hostile, details.get("email").asString());
    }

    @Test
    void shouldPersistEventWhenIpIsNull() {
        auditLogService.logFailedLogin("user@example.com", null);

        JsonNode details = jsonMapper.readTree(savedEntry().getNewValue());

        assertEquals("user@example.com", details.get("email").asString());
        assertTrue(details.get("ip").isNull());
    }

    // ===== Persistence failures never propagate =====

    @Test
    void shouldNotPropagateFailedLoginPersistenceException() {
        when(auditLogRepository.save(any(AuditLog.class)))
                .thenThrow(new RuntimeException("database unavailable"));

        assertDoesNotThrow(
                () -> auditLogService.logFailedLogin("user@example.com", "192.0.2.10")
        );
    }

    @Test
    void shouldNotPropagateBlockedLoginPersistenceException() {
        when(auditLogRepository.save(any(AuditLog.class)))
                .thenThrow(new RuntimeException("database unavailable"));

        assertDoesNotThrow(
                () -> auditLogService.logBlockedLogin("user@example.com", "192.0.2.20")
        );
    }

    @Test
    void shouldNotPropagateUnauthorizedAccessPersistenceException() {
        when(auditLogRepository.save(any(AuditLog.class)))
                .thenThrow(new RuntimeException("database unavailable"));

        assertDoesNotThrow(
                () -> auditLogService.logUnauthorizedAccess(UUID.randomUUID(), UUID.randomUUID())
        );
    }

    @Test
    void shouldNotPropagateCsrfAttemptPersistenceException() {
        when(auditLogRepository.save(any(AuditLog.class)))
                .thenThrow(new RuntimeException("database unavailable"));

        assertDoesNotThrow(
                () -> auditLogService.logCsrfAttempt("198.51.100.7", "/api/csrf/transfer", "POST")
        );
    }

    private AuditLog savedEntry() {
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        return captor.getValue();
    }
}