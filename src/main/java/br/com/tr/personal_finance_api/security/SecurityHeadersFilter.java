package br.com.tr.personal_finance_api.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class SecurityHeadersFilter extends OncePerRequestFilter {

    /*
     * API responses are data, not documents to render: nothing may be loaded from
     * them and they must not be framed.
     */
    private static final String API_CONTENT_SECURITY_POLICY =
            "default-src 'none'; frame-ancestors 'none'";

    @Value("${app.security-mode:SECURE}")
    private String securityMode;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        // The VULNERABLE mode deliberately sends no CSP: with it the browser would
        // block the injected scripts and the XSS demos would demonstrate nothing.
        // Any other value, including a missing one, keeps the policy.
        if (!"VULNERABLE".equalsIgnoreCase(securityMode)) {
            response.setHeader(
                    "Content-Security-Policy",
                    API_CONTENT_SECURITY_POLICY
            );
        }

        // No "preload": it is a commitment that only makes sense once the domain is
        // actually submitted to the browsers' preload list.
        response.setHeader(
                "Strict-Transport-Security",
                "max-age=31536000; includeSubDomains"
        );

        response.setHeader(
                "X-Content-Type-Options",
                "nosniff"
        );

        response.setHeader(
                "X-Frame-Options",
                "DENY"
        );

        // The legacy browser XSS filter introduced vulnerabilities of its own;
        // OWASP recommends turning it off and relying on CSP instead.
        response.setHeader(
                "X-XSS-Protection",
                "0"
        );

        response.setHeader(
                "Referrer-Policy",
                "no-referrer"
        );

        filterChain.doFilter(request, response);
    }
}