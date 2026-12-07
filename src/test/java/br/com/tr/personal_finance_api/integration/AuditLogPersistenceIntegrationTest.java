package br.com.tr.personal_finance_api.integration;

import br.com.tr.personal_finance_api.application.service.AuditLogService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Reads the audit_logs table for real. The unit tests mock the repository and
 * cannot detect a value the database refuses (the columns are JSONB).
 */
@AutoConfigureMockMvc
class AuditLogPersistenceIntegrationTest extends BaseIntegrationTest {

    private static final String AUTH_EVENT_BY_EMAIL =
            "SELECT action, entity_name, new_value ->> 'ip' AS ip, "
                    + "jsonb_typeof(new_value) AS json_type "
                    + "FROM audit_logs WHERE new_value ->> 'email' = ?";

    @Autowired
    private AuditLogService auditLogService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Login falho deve gravar auditoria com e-mail e IP como objeto JSON")
    void shouldPersistFailedLoginAsJsonObject() {
        String email = uniqueEmail();

        auditLogService.logFailedLogin(email, "203.0.113.90");

        List<Map<String, Object>> rows =
                jdbcTemplate.queryForList(AUTH_EVENT_BY_EMAIL, email);

        assertEquals(1, rows.size());
        assertEquals("FAILED_LOGIN", rows.get(0).get("action"));
        assertEquals("AUTH", rows.get(0).get("entity_name"));
        assertEquals("203.0.113.90", rows.get(0).get("ip"));
        assertEquals("object", rows.get(0).get("json_type"));
    }

    @Test
    @DisplayName("Login bloqueado deve gravar auditoria")
    void shouldPersistBlockedLogin() {
        String email = uniqueEmail();

        auditLogService.logBlockedLogin(email, "203.0.113.91");

        List<Map<String, Object>> rows =
                jdbcTemplate.queryForList(AUTH_EVENT_BY_EMAIL, email);

        assertEquals(1, rows.size());
        assertEquals("BLOCKED_LOGIN", rows.get(0).get("action"));
        assertEquals("203.0.113.91", rows.get(0).get("ip"));
    }

    @Test
    @DisplayName("Acesso não autorizado deve gravar auditoria com o recurso e o usuário")
    void shouldPersistUnauthorizedAccess() {
        UUID userId = UUID.randomUUID();
        UUID resourceId = UUID.randomUUID();

        auditLogService.logUnauthorizedAccess(userId, resourceId);

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT action, entity_name, changed_by, new_value "
                        + "FROM audit_logs WHERE entity_id = ?",
                resourceId
        );

        assertEquals(1, rows.size());
        assertEquals("UNAUTHORIZED_ACCESS", rows.get(0).get("action"));
        assertEquals("ACCOUNT", rows.get(0).get("entity_name"));
        assertEquals(userId, rows.get(0).get("changed_by"));
        assertNull(rows.get(0).get("new_value"));
    }

    @Test
    @DisplayName("Tentativa de CSRF deve gravar auditoria com IP, caminho e método")
    void shouldPersistCsrfAttempt() {
        String path = "/api/csrf/" + UUID.randomUUID();

        auditLogService.logCsrfAttempt("198.51.100.7", path, "POST");

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT action, entity_name, new_value ->> 'ip' AS ip, "
                        + "new_value ->> 'method' AS method "
                        + "FROM audit_logs WHERE new_value ->> 'path' = ?",
                path
        );

        assertEquals(1, rows.size());
        assertEquals("CSRF_ATTEMPT", rows.get(0).get("action"));
        assertEquals("SECURITY", rows.get(0).get("entity_name"));
        assertEquals("198.51.100.7", rows.get(0).get("ip"));
        assertEquals("POST", rows.get(0).get("method"));
    }

    @Test
    @DisplayName("Login falho via HTTP deve gerar o registro de auditoria")
    void shouldAuditFailedLoginMadeThroughTheApi() throws Exception {
        String email = uniqueEmail();

        mockMvc.perform(post("/api/auth/login")
                        .with(fromClientIp("192.0.2.91"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"" + email
                                + "\", \"password\": \"wrong-password\"}"))
                .andExpect(status().isUnauthorized());

        List<Map<String, Object>> rows =
                jdbcTemplate.queryForList(AUTH_EVENT_BY_EMAIL, email);

        assertEquals(1, rows.size());
        assertEquals("FAILED_LOGIN", rows.get(0).get("action"));
        assertEquals("192.0.2.91", rows.get(0).get("ip"));
    }

    private String uniqueEmail() {
        return "audit-" + UUID.randomUUID() + "@test.local";
    }
}