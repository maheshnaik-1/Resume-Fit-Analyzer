package com.resumeanalyzer.security;

/**
 * Immutable authenticated user principal. The userId is the authoritative identity;
 * email and name are always resolved from the database when needed.
 */
public record AuthenticatedUser(
        Long userId,
        String email,
        String name
) {
    public String normalizedEmail() {
        return email != null ? email.trim().toLowerCase() : "";
    }
}
