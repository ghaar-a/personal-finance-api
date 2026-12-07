package br.com.tr.personal_finance_api.application.service;

import br.com.tr.personal_finance_api.domain.entity.AuditLog;
import br.com.tr.personal_finance_api.domain.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    private final AuditLogRepository auditLogRepository;
    private final JsonMapper jsonMapper;

    // =========================
    // FAILED LOGIN
    // =========================
    public void logFailedLogin(String email, String ip) {
        log.warn("SECURITY_EVENT failed_login email={} ip={}", email, ip);

        persist("FAILED_LOGIN", "AUTH", null, null, details("email", email, "ip", ip));
    }

    // =========================
    // BLOCKED LOGIN
    // =========================
    public void logBlockedLogin(String email, String ip) {
        log.error("SECURITY_EVENT blocked_login email={} ip={}", email, ip);

        persist("BLOCKED_LOGIN", "AUTH", null, null, details("email", email, "ip", ip));
    }

    // =========================
    // UNAUTHORIZED ACCESS
    // =========================
    public void logUnauthorizedAccess(UUID userId, UUID resourceId) {
        log.warn("SECURITY_EVENT unauthorized_access userId={} resourceId={}", userId, resourceId);

        persist("UNAUTHORIZED_ACCESS", "ACCOUNT", resourceId, userId, null);
    }

    // =========================
    // CSRF ATTEMPT
    // =========================
    public void logCsrfAttempt(String ip, String path, String method) {
        log.warn("SECURITY_EVENT csrf_attempt ip={} path={} method={}", ip, path, method);

        persist(
                "CSRF_ATTEMPT",
                "SECURITY",
                null,
                null,
                details("ip", ip, "path", path, "method", method)
        );
    }

    /*
     * The event details go to the JSONB column new_value as a JSON object. The
     * previous value (old_value) does not apply to security events and is left null.
     */
    private void persist(
            String action,
            String entityName,
            UUID entityId,
            UUID changedBy,
            Map<String, Object> details
    ) {
        try {
            AuditLog entry = AuditLog.builder()
                    .entityName(entityName)
                    .entityId(entityId)
                    .action(action)
                    .newValue(toJson(details))
                    .changedBy(changedBy)
                    .changedAt(OffsetDateTime.now())
                    .build();

            auditLogRepository.save(entry);

        } catch (Exception exception) {
            // Auditing must never break the request that is being audited.
            log.error("Failed to persist audit log ({})", action, exception);
        }
    }

    private String toJson(Map<String, Object> details) {
        return details == null ? null : jsonMapper.writeValueAsString(details);
    }

    // Keeps insertion order and, unlike Map.of, accepts null values.
    private static Map<String, Object> details(Object... keysAndValues) {
        Map<String, Object> details = new LinkedHashMap<>();

        for (int i = 0; i < keysAndValues.length; i += 2) {
            details.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }

        return details;
    }
}