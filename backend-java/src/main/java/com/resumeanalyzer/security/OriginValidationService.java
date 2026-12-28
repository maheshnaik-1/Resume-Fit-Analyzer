package com.resumeanalyzer.security;

import com.resumeanalyzer.config.JwtProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;

/**
 * Enforces strict Origin (with Referer fallback) validation on cookie-authenticated
 * endpoints (/auth/refresh, /auth/logout) to prevent cross-site request forgery.
 */
@Service
public class OriginValidationService {

    private final JwtProperties properties;

    public OriginValidationService(JwtProperties properties) {
        this.properties = properties;
    }

    public void validateCookieRequestOrigin(HttpServletRequest request) {
        List<String> allowed = properties.getAllowedOriginList();
        if (allowed.isEmpty()) {
            throw new AccessDeniedException("Invalid request origin.");
        }

        String candidate = extractNormalizedOrigin(request.getHeader("Origin"));
        if (candidate == null) {
            candidate = extractOriginFromReferer(request.getHeader("Referer"));
        }

        if (candidate == null) {
            throw new AccessDeniedException("Invalid request origin.");
        }

        String finalCandidate = candidate;
        boolean permitted = allowed.stream()
                .map(String::toLowerCase)
                .anyMatch(o -> o.equals(finalCandidate));

        if (!permitted) {
            throw new AccessDeniedException("Invalid request origin.");
        }
    }

    private String extractNormalizedOrigin(String rawOrigin) {
        if (rawOrigin == null || rawOrigin.isBlank() || "null".equalsIgnoreCase(rawOrigin.trim())) {
            return null;
        }
        String trimmed = rawOrigin.trim();
        if (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed.toLowerCase();
    }

    private String extractOriginFromReferer(String referer) {
        if (referer == null || referer.isBlank()) {
            return null;
        }
        try {
            URI uri = new URI(referer.trim());
            if (uri.getScheme() == null || uri.getHost() == null) {
                return null;
            }
            int port = uri.getPort();
            String origin = uri.getScheme() + "://" + uri.getHost() + (port != -1 ? ":" + port : "");
            return origin.toLowerCase();
        } catch (URISyntaxException ex) {
            return null;
        }
    }
}
