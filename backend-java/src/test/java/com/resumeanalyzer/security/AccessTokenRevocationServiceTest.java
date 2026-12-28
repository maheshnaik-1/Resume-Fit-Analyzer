package com.resumeanalyzer.security;

import com.resumeanalyzer.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

class AccessTokenRevocationServiceTest {

    /**
     * Lightweight fake UserRepository backed by a persistent map so we can verify
     * that creating a brand-new AccessTokenRevocationService instance (simulating
     * JVM restart) preserves revocations strictly from persisted state.
     */
    private UserRepository fakeUserRepository(Map<Long, Long> store) {
        return (UserRepository) Proxy.newProxyInstance(
                UserRepository.class.getClassLoader(),
                new Class<?>[]{UserRepository.class},
                (proxy, method, args) -> {
                    if ("findTokenVersionById".equals(method.getName())) {
                        Long id = (Long) args[0];
                        return Optional.ofNullable(store.get(id));
                    }
                    if ("incrementTokenVersion".equals(method.getName())) {
                        Long id = (Long) args[0];
                        if (!store.containsKey(id)) {
                            return 0;
                        }
                        store.merge(id, 1L, Long::sum);
                        return 1;
                    }
                    throw new UnsupportedOperationException("Unexpected method: " + method.getName());
                }
        );
    }

    private Jwt buildJwt(String subject, Object tvClaim) {
        Jwt.Builder builder = Jwt.withTokenValue("tok")
                .header("alg", "HS256")
                .subject(subject)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(900));
        if (tvClaim != null) {
            builder.claim(AccessTokenRevocationService.TOKEN_VERSION_CLAIM, tvClaim);
        }
        return builder.build();
    }

    @Test
    @DisplayName("Revocation persists across new service instances and enforces exact version equality")
    void testRevocationSurvivesNewServiceInstance() {
        Map<Long, Long> persistentDb = new ConcurrentHashMap<>();
        persistentDb.put(1L, 0L);
        persistentDb.put(2L, 0L);
        UserRepository repo = fakeUserRepository(persistentDb);

        AccessTokenRevocationService beforeRestart = new AccessTokenRevocationService(repo);
        Jwt oldToken = buildJwt("1", 0L);
        Jwt otherUserToken = buildJwt("2", 0L);
        assertFalse(beforeRestart.validate(oldToken).hasErrors());

        long nextVersion = beforeRestart.revokeAllAccessTokensForUser(1L);
        assertEquals(1L, nextVersion);
        assertTrue(beforeRestart.validate(oldToken).hasErrors(), "Old token must fail immediately");

        // Simulate full application restart with a brand-new validator instance reading the same DB.
        AccessTokenRevocationService afterRestart = new AccessTokenRevocationService(repo);
        assertTrue(afterRestart.validate(oldToken).hasErrors(), "Revoked tv=0 token must remain rejected after restart");
        assertFalse(afterRestart.validate(otherUserToken).hasErrors(), "Other user's token must remain valid");

        Jwt replacement = buildJwt("1", nextVersion);
        assertFalse(afterRestart.validate(replacement).hasErrors(), "Replacement tv=1 token must succeed after restart");

        Jwt mismatchedHigher = buildJwt("1", 2L);
        assertTrue(afterRestart.validate(mismatchedHigher).hasErrors(), "Token with non-matching version must be rejected");
    }

    @Test
    @DisplayName("Deleted user tokens are rejected immediately; missing tv works only at version 0; malformed tv fails")
    void testDeletedMissingAndMalformedTokenVersion() {
        Map<Long, Long> persistentDb = new ConcurrentHashMap<>();
        persistentDb.put(7L, 0L);
        UserRepository repo = fakeUserRepository(persistentDb);
        AccessTokenRevocationService service = new AccessTokenRevocationService(repo);

        Jwt legacyToken = buildJwt("7", null);
        assertFalse(service.validate(legacyToken).hasErrors());

        service.revokeAllAccessTokensForUser(7L);
        assertTrue(service.validate(legacyToken).hasErrors(), "Missing tv must be rejected after revocation");

        Jwt malformed = buildJwt("7", "not-a-number");
        assertTrue(service.validate(malformed).hasErrors());

        // Deleting user row immediately invalidates even a matching-version token.
        Jwt currentToken = buildJwt("7", 1L);
        assertFalse(service.validate(currentToken).hasErrors());
        persistentDb.remove(7L);
        assertTrue(service.validate(currentToken).hasErrors());
    }
}
