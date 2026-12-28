package com.resumeanalyzer.repository;

import com.resumeanalyzer.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Finds a user by normalized email (trimmed and lowercased).
     * Exact V1.0 Python equivalent:
     * SELECT name, email, password FROM users WHERE LOWER(TRIM(email)) = LOWER(TRIM(?))
     */
    @Query("SELECT u FROM User u WHERE LOWER(TRIM(u.email)) = LOWER(TRIM(:email))")
    Optional<User> findByNormalizedEmail(@Param("email") String email);

    /**
     * Checks if a user exists by normalized email (trimmed and lowercased).
     * Exact V1.0 Python equivalent:
     * SELECT id FROM users WHERE LOWER(TRIM(email)) = LOWER(TRIM(?))
     */
    @Query("SELECT CASE WHEN COUNT(u) > 0 THEN true ELSE false END FROM User u WHERE LOWER(TRIM(u.email)) = LOWER(TRIM(:email))")
    boolean existsByNormalizedEmail(@Param("email") String email);

    @Query("SELECT CASE WHEN COUNT(u) > 0 THEN true ELSE false END FROM User u WHERE LOWER(TRIM(u.email)) = LOWER(TRIM(:email)) AND u.id <> :id")
    boolean existsByNormalizedEmailAndIdNot(@Param("email") String email, @Param("id") Long id);

    @Query("SELECT u.tokenVersion FROM User u WHERE u.id = :id")
    Optional<Long> findTokenVersionById(@Param("id") Long id);

    /**
     * Atomically increments the persistent token_version column for a user so
     * concurrent password changes or logout-all calls cannot lose an increment.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE User u SET u.tokenVersion = COALESCE(u.tokenVersion, 0) + 1 WHERE u.id = :id")
    int incrementTokenVersion(@Param("id") Long id);
}
