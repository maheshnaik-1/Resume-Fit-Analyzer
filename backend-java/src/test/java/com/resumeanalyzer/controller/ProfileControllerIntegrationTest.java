package com.resumeanalyzer.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumeanalyzer.dto.ChangePasswordRequest;
import com.resumeanalyzer.dto.DeleteAccountRequest;
import com.resumeanalyzer.dto.UpdateProfileRequest;
import com.resumeanalyzer.dto.UserLoginRequest;
import com.resumeanalyzer.entity.Notification;
import com.resumeanalyzer.entity.RefreshToken;
import com.resumeanalyzer.entity.ResumeHistory;
import com.resumeanalyzer.entity.User;
import com.resumeanalyzer.repository.NotificationRepository;
import com.resumeanalyzer.repository.RefreshTokenRepository;
import com.resumeanalyzer.repository.ResumeHistoryRepository;
import com.resumeanalyzer.repository.UserRepository;
import com.resumeanalyzer.security.AccessTokenRevocationService;
import com.resumeanalyzer.security.RefreshTokenService;
import jakarta.servlet.http.Cookie;
import javax.crypto.SecretKey;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:target/profile_test.db",
        "spring.datasource.driver-class-name=org.sqlite.JDBC",
        "spring.jpa.database-platform=org.hibernate.community.dialect.SQLiteDialect",
        "spring.jpa.hibernate.ddl-auto=none"
})
public class ProfileControllerIntegrationTest {

    private static final String ALLOWED_ORIGIN = "http://localhost:5173";
    private static final String ALICE_EMAIL = "alice@profile.test";
    private static final String BOB_EMAIL = "bob@profile.test";
    private static final String PASSWORD = "InitialPassword123!";

    @BeforeAll
    static void initIsolatedDatabase() throws Exception {
        Path dbPath = Path.of("target", "profile_test.db");
        Files.createDirectories(dbPath.getParent());
        Files.deleteIfExists(dbPath);

        String schemaSql = Files.readString(
                Path.of("src", "test", "resources", "db", "test_base_schema.sql"),
                StandardCharsets.UTF_8
        );
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
             Statement stmt = conn.createStatement()) {
            StringBuilder cleaned = new StringBuilder();
            for (String line : schemaSql.split("\\R")) {
                if (!line.trim().startsWith("--")) {
                    cleaned.append(line).append('\n');
                }
            }
            for (String part : cleaned.toString().split(";")) {
                String sql = part.trim();
                if (!sql.isEmpty()) {
                    stmt.execute(sql);
                }
            }
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private ResumeHistoryRepository resumeHistoryRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private RefreshTokenService refreshTokenService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private SecretKey jwtSecretKey;

    private User alice;
    private User bob;
    private String aliceToken;
    private Cookie aliceRefreshCookie;

    @BeforeEach
    void setUp() throws Exception {
        refreshTokenRepository.deleteAll();
        notificationRepository.deleteAll();
        resumeHistoryRepository.deleteAll();
        userRepository.deleteAll();

        alice = userRepository.save(new User("Alice", ALICE_EMAIL, passwordEncoder.encode(PASSWORD)));
        bob = userRepository.save(new User("Bob", BOB_EMAIL, passwordEncoder.encode(PASSWORD)));

        // Include legacy mixed-case/whitespace rows for Alice to verify case-insensitive cascade
        resumeHistoryRepository.save(new ResumeHistory(
                "  ALICE@profile.test  ", "Google", "Java Developer", 83.33, "2026-12-01 10:00:00",
                "{\"company\":\"Google\",\"role\":\"Java Developer\",\"ats_score\":83.33}"
        ));
        resumeHistoryRepository.save(new ResumeHistory(
                BOB_EMAIL, "Amazon", "Backend Engineer", 75.0, "2026-12-01 11:00:00",
                "{\"company\":\"Amazon\",\"role\":\"Backend Engineer\",\"ats_score\":75.0}"
        ));

        notificationRepository.save(new Notification("  Alice@PROFILE.TEST ", "Resume analyzed for Google", "analysis", 0, "2026-12-01 10:00:00"));
        notificationRepository.save(new Notification(ALICE_EMAIL, "Already read alert", "analysis", 1, "2026-11-30 10:00:00"));
        notificationRepository.save(new Notification(BOB_EMAIL, "Bob notification", "analysis", 0, "2026-12-01 11:00:00"));

        MvcResult loginRes = loginAs(ALICE_EMAIL, PASSWORD);
        JsonNode body = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        aliceToken = body.get("accessToken").asText();
        aliceRefreshCookie = loginRes.getResponse().getCookie("rfa_refresh");
    }

    private MvcResult loginAs(String email, String password) throws Exception {
        return mockMvc.perform(post("/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UserLoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Test
    @DisplayName("Unauthenticated requests to all /profile endpoints return 401")
    void testUnauthenticatedRejected() throws Exception {
        mockMvc.perform(get("/profile")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/profile").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/profile/password").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/profile").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("GET /profile returns current user summary counts and never exposes password hash")
    void testGetProfile() throws Exception {
        mockMvc.perform(get("/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(alice.getId().intValue())))
                .andExpect(jsonPath("$.name", is("Alice")))
                .andExpect(jsonPath("$.email", is(ALICE_EMAIL)))
                .andExpect(jsonPath("$.totalAnalyses", is(1)))
                .andExpect(jsonPath("$.unreadNotifications", is(1)))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @DisplayName("PUT /profile updates name without changing email (no false 409)")
    void testUpdateNameOnly() throws Exception {
        mockMvc.perform(put("/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileRequest("Alice Updated", "  ALICE@profile.test "))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("Alice Updated")))
                .andExpect(jsonPath("$.email", is(ALICE_EMAIL)))
                .andExpect(jsonPath("$.emailChanged", is(false)));

        User reloaded = userRepository.findById(alice.getId()).orElseThrow();
        assertEquals("Alice Updated", reloaded.getName());
    }

    @Test
    @DisplayName("PUT /profile cascades email changes atomically to resume_history and notifications and preserves Bob")
    void testUpdateEmailCascadesAtomically() throws Exception {
        String newEmail = "alice.new@profile.test";

        mockMvc.perform(put("/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileRequest("Alice New", "  ALICE.NEW@PROFILE.TEST  "))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("Alice New")))
                .andExpect(jsonPath("$.email", is(newEmail)))
                .andExpect(jsonPath("$.emailChanged", is(true)));

        // Existing JWT (sub=alice.id) immediately reads migrated history & notifications
        mockMvc.perform(get("/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].company", is("Google")));

        mockMvc.perform(get("/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", is(2)));

        // Old email path must now return 403
        mockMvc.perform(get("/history/" + ALICE_EMAIL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isForbidden());

        // Legacy counts preserved, Bob untouched
        assertEquals(0, resumeHistoryRepository.countByNormalizedEmail(ALICE_EMAIL));
        assertEquals(1, resumeHistoryRepository.countByNormalizedEmail(newEmail));
        assertEquals(2, notificationRepository.findTop10ByEmailOrderByCreatedAtDesc(newEmail).size());
        assertEquals(1, resumeHistoryRepository.countByNormalizedEmail(BOB_EMAIL));
        assertEquals(1, notificationRepository.findTop10ByEmailOrderByCreatedAtDesc(BOB_EMAIL).size());
    }

    @Test
    @DisplayName("PUT /profile rejects duplicate email with 409 and leaves DB unchanged")
    void testUpdateEmailDuplicateReturns409() throws Exception {
        mockMvc.perform(put("/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileRequest("Alice Hijack", BOB_EMAIL))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", is("Email already exists")));

        User reloaded = userRepository.findById(alice.getId()).orElseThrow();
        assertEquals("Alice", reloaded.getName());
        assertEquals(ALICE_EMAIL, reloaded.getEmail());
        assertEquals(1, resumeHistoryRepository.countByNormalizedEmail(ALICE_EMAIL));
    }

    @Test
    @DisplayName("PUT /profile validates blank name and invalid email with 400")
    void testUpdateProfileValidation() throws Exception {
        mockMvc.perform(put("/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProfileRequest("", "not-an-email"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name", not(emptyOrNullString())))
                .andExpect(jsonPath("$.errors.email", not(emptyOrNullString())));
    }

    @Test
    @DisplayName("PUT /profile/password validates wrong current password, mismatch, short, and reuse with 400 (never 401)")
    void testChangePasswordValidationAndErrors() throws Exception {
        mockMvc.perform(put("/profile/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangePasswordRequest("WrongPass!", "NewPass123!", "NewPass123!"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", is("Current password is incorrect.")));

        mockMvc.perform(put("/profile/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangePasswordRequest(PASSWORD, "NewPass123!", "Mismatch!"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", is("New password and confirmation do not match.")));

        mockMvc.perform(put("/profile/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangePasswordRequest(PASSWORD, "123", "123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword", not(emptyOrNullString())));

        mockMvc.perform(put("/profile/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangePasswordRequest(PASSWORD, PASSWORD, PASSWORD))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", is("New password must be different from your current password.")));

        // Failed password-change attempts must NEVER revoke the user's current access token.
        mockMvc.perform(get("/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("PUT /profile/password updates BCrypt hash, immediately revokes prior access/refresh tokens, and keeps current session active")
    void testChangePasswordRotatesCurrentAndRevokesOthers() throws Exception {
        // Create a second login session for Alice (simulating another device)
        MvcResult otherDeviceLogin = loginAs(ALICE_EMAIL, PASSWORD);
        String otherDeviceAccessToken = objectMapper.readTree(otherDeviceLogin.getResponse().getContentAsString())
                .get("accessToken").asText();
        Cookie otherDeviceCookie = otherDeviceLogin.getResponse().getCookie("rfa_refresh");
        assertNotNull(otherDeviceCookie);

        // Also create a session for Bob to verify isolation
        MvcResult bobLogin = loginAs(BOB_EMAIL, PASSWORD);
        String bobAccessToken = objectMapper.readTree(bobLogin.getResponse().getContentAsString())
                .get("accessToken").asText();
        Cookie bobCookie = bobLogin.getResponse().getCookie("rfa_refresh");
        assertNotNull(bobCookie);

        String newPassword = "UpdatedStrongPassword456!";
        MvcResult changeRes = mockMvc.perform(put("/profile/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangePasswordRequest(PASSWORD, newPassword, newPassword))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("Password changed successfully")))
                .andExpect(jsonPath("$.accessToken", not(emptyOrNullString())))
                .andExpect(jsonPath("$.tokenType", is("Bearer")))
                .andReturn();

        String replacementAccessToken = objectMapper.readTree(changeRes.getResponse().getContentAsString())
                .get("accessToken").asText();
        Cookie freshCookie = changeRes.getResponse().getCookie("rfa_refresh");
        assertNotNull(freshCookie);
        assertTrue(freshCookie.isHttpOnly());

        // Old access tokens (current device pre-change & other device) are IMMEDIATELY rejected with 401.
        mockMvc.perform(get("/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherDeviceAccessToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherDeviceAccessToken))
                .andExpect(status().isUnauthorized());

        // Replacement access token works IMMEDIATELY.
        mockMvc.perform(get("/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + replacementAccessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is(ALICE_EMAIL)));

        // Persistent token_version in SQLite must have incremented to 1, so a brand-new validator
        // instance (simulating full JVM restart) still rejects both old tokens and accepts the replacement.
        assertEquals(1L, userRepository.findTokenVersionById(alice.getId()).orElseThrow());
        assertEquals(0L, userRepository.findTokenVersionById(bob.getId()).orElseThrow());

        NimbusJwtDecoder restartedDecoder = NimbusJwtDecoder.withSecretKey(jwtSecretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        restartedDecoder.setJwtValidator(new AccessTokenRevocationService(userRepository));
        assertThrows(JwtValidationException.class, () -> restartedDecoder.decode(aliceToken));
        assertThrows(JwtValidationException.class, () -> restartedDecoder.decode(otherDeviceAccessToken));
        assertDoesNotThrow(() -> restartedDecoder.decode(replacementAccessToken));
        assertDoesNotThrow(() -> restartedDecoder.decode(bobAccessToken));

        // Prior refresh tokens must be revoked with REASON_PASSWORD_CHANGE
        String oldHash = refreshTokenService.hashToken(aliceRefreshCookie.getValue());
        RefreshToken oldRow = refreshTokenRepository.findByTokenHash(oldHash).orElseThrow();
        assertEquals(RefreshToken.REASON_PASSWORD_CHANGE, oldRow.getRevokedReason());

        // Other device refresh must fail with 401
        mockMvc.perform(post("/auth/refresh")
                        .header("Origin", ALLOWED_ORIGIN)
                        .cookie(otherDeviceCookie))
                .andExpect(status().isUnauthorized());

        // Current device's new refresh cookie MUST succeed
        mockMvc.perform(post("/auth/refresh")
                        .header("Origin", ALLOWED_ORIGIN)
                        .cookie(freshCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", not(emptyOrNullString())));

        // Bob's access token and refresh session remain completely active
        mockMvc.perform(get("/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobAccessToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/auth/refresh")
                        .header("Origin", ALLOWED_ORIGIN)
                        .cookie(bobCookie))
                .andExpect(status().isOk());

        // Old password fails login, new password succeeds
        mockMvc.perform(post("/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UserLoginRequest(ALICE_EMAIL, PASSWORD))))
                .andExpect(status().isUnauthorized());

        loginAs(ALICE_EMAIL, newPassword);
    }

    @Test
    @DisplayName("DELETE /profile rejects wrong password with 400 and preserves all data")
    void testDeleteAccountWrongPassword() throws Exception {
        mockMvc.perform(delete("/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DeleteAccountRequest("WrongPass!"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", is("Current password is incorrect.")));

        assertTrue(userRepository.findById(alice.getId()).isPresent());
        assertEquals(1, resumeHistoryRepository.countByNormalizedEmail(ALICE_EMAIL));
        long aliceNotifCount = notificationRepository.findAll().stream()
                .filter(n -> ALICE_EMAIL.equalsIgnoreCase(n.getEmail().trim()))
                .count();
        assertEquals(2, aliceNotifCount);
    }

    @Test
    @DisplayName("DELETE /profile deletes user, history, notifications, refresh tokens, clears cookie, and leaves Bob intact")
    void testDeleteAccountSuccess() throws Exception {
        mockMvc.perform(delete("/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DeleteAccountRequest(PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(jsonPath("$.message", is("Account deleted successfully")));

        assertFalse(userRepository.findById(alice.getId()).isPresent());
        assertEquals(0, resumeHistoryRepository.countByNormalizedEmail(ALICE_EMAIL));
        long remainingAliceNotifs = notificationRepository.findAll().stream()
                .filter(n -> ALICE_EMAIL.equalsIgnoreCase(n.getEmail().trim()))
                .count();
        assertEquals(0, remainingAliceNotifs);
        assertEquals(0, refreshTokenRepository.countByUserIdAndRevokedAtIsNull(alice.getId()));

        // Existing unexpired JWT for deleted user is immediately rejected with 401
        mockMvc.perform(get("/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isUnauthorized());

        // Bob remains completely untouched
        assertTrue(userRepository.findById(bob.getId()).isPresent());
        assertEquals(1, resumeHistoryRepository.countByNormalizedEmail(BOB_EMAIL));
        List<Notification> bobNotifs = notificationRepository.findTop10ByEmailOrderByCreatedAtDesc(BOB_EMAIL);
        assertEquals(1, bobNotifs.size());
    }

    @Test
    @DisplayName("Migration V3 adds token_version=0 to existing legacy users without altering BCrypt hashes, history, or notifications")
    void testMigrationV3PreservesLegacyData() throws Exception {
        Path legacyDb = Path.of("target", "v3_migration_check.db");
        Files.deleteIfExists(legacyDb);
        try {
            String schemaSql = Files.readString(
                    Path.of("src", "test", "resources", "db", "test_base_schema.sql"),
                    StandardCharsets.UTF_8
            );
            String v3Sql = Files.readString(
                    Path.of("src", "main", "resources", "db", "migration", "V3__add_user_token_version.sql"),
                    StandardCharsets.UTF_8
            );
            String legacyHash = "$2b$12$abcdefghijklmnopqrstuv1234567890123456789012345678901";

            try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + legacyDb);
                 Statement stmt = conn.createStatement()) {
                StringBuilder cleanedSchema = new StringBuilder();
                for (String line : schemaSql.split("\\R")) {
                    if (!line.trim().startsWith("--")) {
                        cleanedSchema.append(line).append('\n');
                    }
                }
                for (String s : cleanedSchema.toString().split(";")) {
                    if (!s.trim().isEmpty()) stmt.execute(s.trim());
                }
                stmt.execute("INSERT INTO users (name, email, password) VALUES ('Legacy', 'legacy@test.local', '" + legacyHash + "')");
                stmt.execute("INSERT INTO resume_history (email, company, role, ats_score, analyzed_at, result_json) VALUES ('legacy@test.local', 'Google', 'Java Developer', 80.0, '2026-01-01 10:00:00', '{}')");
                stmt.execute("INSERT INTO notifications (email, message, type, is_read, created_at) VALUES ('legacy@test.local', 'Alert', 'analysis', 0, '2026-01-01 10:00:00')");

                StringBuilder cleanedV3 = new StringBuilder();
                for (String line : v3Sql.split("\\R")) {
                    if (!line.trim().startsWith("--")) {
                        cleanedV3.append(line).append('\n');
                    }
                }
                for (String s : cleanedV3.toString().split(";")) {
                    if (!s.trim().isEmpty()) stmt.execute(s.trim());
                }

                try (var rs = stmt.executeQuery("SELECT password, token_version FROM users WHERE email = 'legacy@test.local'")) {
                    assertTrue(rs.next());
                    assertEquals(legacyHash, rs.getString("password"));
                    assertEquals(0L, rs.getLong("token_version"));
                }
                try (var rs = stmt.executeQuery("SELECT COUNT(*) FROM resume_history WHERE email = 'legacy@test.local'")) {
                    assertTrue(rs.next());
                    assertEquals(1, rs.getInt(1));
                }
                try (var rs = stmt.executeQuery("SELECT COUNT(*) FROM notifications WHERE email = 'legacy@test.local'")) {
                    assertTrue(rs.next());
                    assertEquals(1, rs.getInt(1));
                }
            }
        } finally {
            Files.deleteIfExists(legacyDb);
        }
    }
}
