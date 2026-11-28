package br.com.tr.personal_finance_api.interfaces.exception;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class SecurityExceptionHandlerTest {

    private JsonMapper objectMapper;
    private SecurityExceptionHandler handler;

    @BeforeEach
    void setUp() {
        objectMapper = JsonMapper.builder().build();
        handler = new SecurityExceptionHandler(objectMapper);
        MDC.clear();
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    @DisplayName("Deve retornar JSON 401 com correlation ID do MDC")
    void shouldReturnUnauthorizedResponseWithCorrelationId() throws Exception {
        String correlationId = "request-123";
        MDC.put("correlationId", correlationId);

        MockHttpServletRequest request = request("/api/accounts/secure/1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.commence(
                request,
                response,
                new BadCredentialsException("Invalid credentials")
        );

        JsonNode body = objectMapper.readTree(response.getContentAsByteArray());

        assertEquals(401, response.getStatus());
        assertEquals("application/json", response.getContentType());
        assertEquals(ErrorCode.UNAUTHORIZED.name(), body.get("code").asString());
        assertEquals("Unauthorized", body.get("message").asString());
        assertEquals(401, body.get("status").asInt());
        assertEquals("/api/accounts/secure/1", body.get("path").asString());
        assertEquals(correlationId, body.get("correlationId").asString());
        assertTrue(body.hasNonNull("timestamp"));
    }

    @Test
    @DisplayName("Deve usar no-id quando não houver correlation ID no MDC")
    void shouldUseFallbackCorrelationIdWhenMdcIsEmpty() throws Exception {
        MockHttpServletRequest request = request("/api/private");
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.commence(
                request,
                response,
                new BadCredentialsException("Invalid credentials")
        );

        JsonNode body = objectMapper.readTree(response.getContentAsByteArray());

        assertEquals(401, response.getStatus());
        assertEquals("no-id", body.get("correlationId").asString());
        assertEquals("/api/private", body.get("path").asString());
    }

    @Test
    @DisplayName("Deve retornar JSON 403 com correlation ID do MDC")
    void shouldReturnForbiddenResponseWithCorrelationId() throws Exception {
        String correlationId = "request-456";
        MDC.put("correlationId", correlationId);

        MockHttpServletRequest request = request("/api/admin");
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.handle(
                request,
                response,
                new AccessDeniedException("Insufficient permissions")
        );

        JsonNode body = objectMapper.readTree(response.getContentAsByteArray());

        assertEquals(403, response.getStatus());
        assertEquals("application/json", response.getContentType());
        assertEquals(ErrorCode.FORBIDDEN.name(), body.get("code").asString());
        assertEquals("Access denied", body.get("message").asString());
        assertEquals(403, body.get("status").asInt());
        assertEquals("/api/admin", body.get("path").asString());
        assertEquals(correlationId, body.get("correlationId").asString());
        assertTrue(body.hasNonNull("timestamp"));
    }

    private MockHttpServletRequest request(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI(path);
        return request;
    }
}