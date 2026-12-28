package com.resumeanalyzer.security;

import com.resumeanalyzer.entity.User;
import com.resumeanalyzer.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resolves the authoritative current user from the immutable JWT subject (userId)
 * by querying the users table. Never trusts JWT email claims or request parameters
 * as proof of identity.
 */
@Service
public class CurrentUserService {

    private final UserRepository userRepository;

    public CurrentUserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public Long requireCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new BadCredentialsException("Authentication required.");
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof Jwt jwt) {
            return parseUserId(jwt.getSubject());
        }
        if (principal instanceof AuthenticatedUser user) {
            return user.userId();
        }
        throw new BadCredentialsException("Authentication required.");
    }

    @Transactional(readOnly = true)
    public AuthenticatedUser requireCurrentUser() {
        Long userId = requireCurrentUserId();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BadCredentialsException("Account is no longer active."));
        String normalizedEmail = normalizeEmail(user.getEmail());
        return new AuthenticatedUser(user.getId(), normalizedEmail, user.getName());
    }

    @Transactional(readOnly = true)
    public AuthenticatedUser requireMatchingEmail(String suppliedEmail) {
        AuthenticatedUser current = requireCurrentUser();
        String normalizedSupplied = normalizeEmail(suppliedEmail);
        if (normalizedSupplied.isEmpty() || !current.normalizedEmail().equals(normalizedSupplied)) {
            throw new AccessDeniedException("You do not have permission to access this resource.");
        }
        return current;
    }

    public void assertOwnsEmail(AuthenticatedUser current, String resourceEmail) {
        String normalizedResource = normalizeEmail(resourceEmail);
        if (normalizedResource.isEmpty() || !current.normalizedEmail().equals(normalizedResource)) {
            throw new AccessDeniedException("You do not have permission to access this resource.");
        }
    }

    public String normalizeEmail(String email) {
        return email != null ? email.trim().toLowerCase() : "";
    }

    private Long parseUserId(String subject) {
        if (subject == null || subject.isBlank()) {
            throw new BadCredentialsException("Invalid authentication token subject.");
        }
        try {
            return Long.parseLong(subject.trim());
        } catch (NumberFormatException ex) {
            throw new BadCredentialsException("Invalid authentication token subject.");
        }
    }
}
