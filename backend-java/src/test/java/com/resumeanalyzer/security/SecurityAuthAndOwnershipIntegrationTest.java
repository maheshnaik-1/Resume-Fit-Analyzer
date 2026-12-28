package com.resumeanalyzer.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumeanalyzer.config.DatabaseMigrationRunner;
import com.resumeanalyzer.dto.UserLoginRequest;
import com.resumeanalyzer.dto.UserSignupRequest;
import com.resumeanalyzer.entity.Notification;
import com.resumeanalyzer.entity.RefreshToken;
import com.resumeanalyzer.entity.ResumeHistory;
import com.resumeanalyzer.entity.User;
import com.resumeanalyzer.exception.RefreshTokenConflictException;
import com.resumeanalyzer.repository.NotificationRepository;
import com.resumeanalyzer.repository.RefreshTokenRepository;
import com.resumeanalyzer.repository.ResumeHistoryRepository;
import com.resumeanalyzer.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Fully isolated security integration tests backed by a synthetic SQLite database
 * (target/security_test.db). Never touches the legacy migration database.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:target/security_test.db",
        "spring.datasource.driver-class-name=org.sqlite.JDBC",
        "spring.jpa.database-platform=org.hibernate.community.dialect.SQLiteDialect",
        "spring.jpa.hibernate.ddl-auto=none",
        "app.security.refresh-grace-seconds=2"
})
public class SecurityAuthAndOwnershipIntegrationTest {

    private static final String ALLOWED_ORIGIN = "http://localhost:5173";
    private static final String EVIL_ORIGIN = "https://attacker.example.com";
    private static final String ALICE_EMAIL = "alice@security.test";
    private static final String BOB_EMAIL = "bob@security.test";
    private static final String PASSWORD = "StrongPassword123!";

    @BeforeAll
    static void initIsolatedDatabase() throws Exception {
        Path dbPath = Path.of("target", "security_test.db");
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
    @Autowired private JwtDecoder jwtDecoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private DataSource dataSource;
    @Autowired private DatabaseMigrationRunner databaseMigrationRunner;
    @Autowired private PlatformTransactionManager transactionManager;

    private User alice;
    private User bob;
    private String aliceToken;
    private Cookie aliceRefreshCookie;
    private String bobToken;
    private ResumeHistory bobHistory;

    @BeforeEach
    void setUp() throws Exception {
        refreshTokenRepository.deleteAll();
        notificationRepository.deleteAll();
        resumeHistoryRepository.deleteAll();
        userRepository.deleteAll();

        alice = userRepository.save(new User("Alice", ALICE_EMAIL, passwordEncoder.encode(PASSWORD)));
        bob = userRepository.save(new User("Bob", BOB_EMAIL, passwordEncoder.encode(PASSWORD)));

        bobHistory = resumeHistoryRepository.save(new ResumeHistory(
                BOB_EMAIL,
                "Google",
                "Java Developer",
                83.33,
                "2026-11-01 10:00:00",
                """
                {"filename":"bob.pdf","company":"Google","role":"Java Developer","target_company":"Google","target_role":"Java Developer","ats_score":83.33}
                """
        ));
        notificationRepository.save(new Notification(
                BOB_EMAIL,
                "Resume analyzed for Google - Java Developer",
                "analysis",
                0,
                "2026-11-01 10:00:00"
        ));

        MvcResult aliceLogin = loginAs(ALICE_EMAIL, PASSWORD);
        JsonNode aliceBody = objectMapper.readTree(aliceLogin.getResponse().getContentAsString());
        aliceToken = aliceBody.get("accessToken").asText();
        aliceRefreshCookie = aliceLogin.getResponse().getCookie("rfa_refresh");

        MvcResult bobLogin = loginAs(BOB_EMAIL, PASSWORD);
        JsonNode bobBody = objectMapper.readTree(bobLogin.getResponse().getContentAsString());
        bobToken = bobBody.get("accessToken").asText();
    }

    private MvcResult loginAs(String email, String password) throws Exception {
        return mockMvc.perform(post("/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UserLoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
    }

    private byte[] samplePdfBytes() throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText("Experienced Java Developer with Spring Boot, SQL, REST API, and Git.");
                cs.endText();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    @DisplayName("Versioned SQL migration V1 is recorded in schema_migrations and creates refresh_tokens")
    void testMigrationApplied() {
        Integer migrationCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM schema_migrations WHERE version = 'V1'",
                Integer.class
        );
        assertEquals(1, migrationCount);
    }

    @Test
    @DisplayName("Login issues HS256 JWT with immutable numeric userId as subject and HttpOnly refresh cookie")
    void testJwtUsesImmutableUserId() {
        assertNotNull(aliceToken);
        assertNotNull(aliceRefreshCookie);
        assertTrue(aliceRefreshCookie.isHttpOnly());

        Jwt decoded = jwtDecoder.decode(aliceToken);
        assertEquals(String.valueOf(alice.getId()), decoded.getSubject());
        assertNull(decoded.getClaim("email"), "JWT should not rely on mutable email claim");

        // Plaintext refresh token must NEVER be stored in SQLite
        String storedHash = refreshTokenService.hashToken(aliceRefreshCookie.getValue());
        RefreshToken tokenEntity = refreshTokenRepository.findByTokenHash(storedHash).orElseThrow();
        assertNotEquals(aliceRefreshCookie.getValue(), tokenEntity.getTokenHash());
        assertEquals(alice.getId(), tokenEntity.getUserId());
    }

    @Test
    @DisplayName("Failed login returns HTTP 401 with generic message for both unknown email and wrong password")
    void testFailedLoginGeneric401() throws Exception {
        mockMvc.perform(post("/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UserLoginRequest("nobody@security.test", PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail", is("Invalid email or password")));

        mockMvc.perform(post("/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UserLoginRequest(ALICE_EMAIL, "WrongPassword!"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail", is("Invalid email or password")));
    }

    @Test
    @DisplayName("Duplicate signup returns HTTP 409 Conflict")
    void testDuplicateSignupReturns409() throws Exception {
        mockMvc.perform(post("/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UserSignupRequest("Alice 2", ALICE_EMAIL, PASSWORD))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", is("Email already exists")));
    }

    @Test
    @DisplayName("Unauthenticated requests to all protected endpoints return HTTP 401 JSON")
    void testUnauthenticatedReturns401() throws Exception {
        mockMvc.perform(get("/history")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail", not(emptyOrNullString())));
        mockMvc.perform(get("/history/" + BOB_EMAIL)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/history/result/" + bobHistory.getId())).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/history/" + bobHistory.getId())).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/dashboard-stats")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/dashboard-stats/" + BOB_EMAIL)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/notifications/" + BOB_EMAIL)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/notifications/read")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/notifications/read/" + BOB_EMAIL)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/logout-all")).andExpect(status().isUnauthorized());
        mockMvc.perform(multipart("/upload")
                        .file(new MockMultipartFile("file", "r.pdf", "application/pdf", samplePdfBytes()))
                        .param("company", "Google")
                        .param("role", "Java Developer"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Cross-user access is blocked with HTTP 403 and Bob's data remains untouched")
    void testCrossUserAccessPrevented() throws Exception {
        // History list by Bob's email
        mockMvc.perform(get("/history/" + BOB_EMAIL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isForbidden());

        // History result by Bob's record ID
        mockMvc.perform(get("/history/result/" + bobHistory.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isForbidden());

        // Delete Bob's record
        mockMvc.perform(delete("/history/" + bobHistory.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isForbidden());
        assertTrue(resumeHistoryRepository.findById(bobHistory.getId()).isPresent());

        // Dashboard stats
        mockMvc.perform(get("/dashboard-stats/" + BOB_EMAIL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isForbidden());

        // Notifications read & mark read
        mockMvc.perform(get("/notifications/" + BOB_EMAIL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/notifications/read/" + BOB_EMAIL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isForbidden());
        List<Notification> bobNotifs = notificationRepository.findTop10ByEmailOrderByCreatedAtDesc(BOB_EMAIL);
        assertEquals(1, bobNotifs.size());
        assertEquals(0, bobNotifs.get(0).getIsRead());

        // Upload spoofing Bob's email
        mockMvc.perform(multipart("/upload")
                        .file(new MockMultipartFile("file", "r.pdf", "application/pdf", samplePdfBytes()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .param("company", "Google")
                        .param("role", "Java Developer")
                        .param("email", BOB_EMAIL))
                .andExpect(status().isForbidden());
        assertEquals(1, resumeHistoryRepository.findByEmail(BOB_EMAIL).size());

        // Bob can still access his own record
        mockMvc.perform(get("/history/result/" + bobHistory.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.company", is("Google")));
    }

    @Test
    @DisplayName("Authoritative email is resolved from DB via immutable userId when user email changes")
    void testImmutableUserIdResolvesCurrentEmailFromDb() throws Exception {
        String updatedEmail = "alice.updated@security.test";
        resumeHistoryRepository.save(new ResumeHistory(
                updatedEmail, "Amazon", "SDE", 90.0, "2026-11-02 10:00:00",
                "{\"company\":\"Amazon\",\"role\":\"SDE\",\"ats_score\":90.0}"
        ));

        // Simulate email update directly in DB while keeping Alice's original JWT (sub=alice.id)
        alice.setEmail(updatedEmail);
        userRepository.save(alice);

        // Old email path must now return 403
        mockMvc.perform(get("/history/" + ALICE_EMAIL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isForbidden());

        // Canonical /history resolves updated email strictly from DB via userId
        mockMvc.perform(get("/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].company", is("Amazon")));
    }

    @Test
    @DisplayName("Refresh rotation succeeds, grace-window duplicate returns 409 without revoking family, late replay revokes family")
    void testRefreshRotationGraceWindowAndReplayDetection() throws Exception {
        Cookie originalCookie = aliceRefreshCookie;

        // 1. Rotate original -> successor1
        MvcResult firstRotate = mockMvc.perform(post("/auth/refresh")
                        .header("Origin", ALLOWED_ORIGIN)
                        .cookie(originalCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", not(emptyOrNullString())))
                .andReturn();
        Cookie successor1 = firstRotate.getResponse().getCookie("rfa_refresh");
        assertNotNull(successor1);
        assertNotEquals(originalCookie.getValue(), successor1.getValue());

        // 2. Concurrent replay of original inside 2s grace window -> 409 WITHOUT revoking family
        mockMvc.perform(post("/auth/refresh")
                        .header("Origin", ALLOWED_ORIGIN)
                        .cookie(originalCookie))
                .andExpect(status().isConflict());

        // Successor1 MUST still be valid!
        MvcResult secondRotate = mockMvc.perform(post("/auth/refresh")
                        .header("Origin", ALLOWED_ORIGIN)
                        .cookie(successor1))
                .andExpect(status().isOk())
                .andReturn();
        Cookie successor2 = secondRotate.getResponse().getCookie("rfa_refresh");
        assertNotNull(successor2);

        // 3. Age original token's revoked_at past grace window to simulate delayed replay attack
        String originalHash = refreshTokenService.hashToken(originalCookie.getValue());
        RefreshToken aged = refreshTokenRepository.findByTokenHash(originalHash).orElseThrow();
        aged.setRevokedAt(Instant.now().minusSeconds(60).toString());
        refreshTokenRepository.save(aged);

        // Replay outside grace window -> 401 AND revokes entire family including successor2!
        mockMvc.perform(post("/auth/refresh")
                        .header("Origin", ALLOWED_ORIGIN)
                        .cookie(originalCookie))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/auth/refresh")
                        .header("Origin", ALLOWED_ORIGIN)
                        .cookie(successor2))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Strict Origin validation rejects missing or disallowed Origin on /auth/refresh and /auth/logout")
    void testStrictOriginValidation() throws Exception {
        mockMvc.perform(post("/auth/refresh")
                        .cookie(aliceRefreshCookie))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/auth/refresh")
                        .header("Origin", EVIL_ORIGIN)
                        .cookie(aliceRefreshCookie))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/auth/logout")
                        .header("Origin", EVIL_ORIGIN)
                        .cookie(aliceRefreshCookie))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Logout revokes refresh token, clears cookie, and blocks future refresh")
    void testLogoutRevokesAndClearsCookie() throws Exception {
        mockMvc.perform(post("/auth/logout")
                        .header("Origin", ALLOWED_ORIGIN)
                        .cookie(aliceRefreshCookie))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));

        mockMvc.perform(post("/auth/refresh")
                        .header("Origin", ALLOWED_ORIGIN)
                        .cookie(aliceRefreshCookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Logout-all revokes all refresh sessions for current user without affecting other users")
    void testLogoutAll() throws Exception {
        long bobBefore = refreshTokenRepository.countByUserIdAndRevokedAtIsNull(bob.getId());
        assertTrue(bobBefore > 0);

        mockMvc.perform(post("/auth/logout-all")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk());

        assertEquals(0, refreshTokenRepository.countByUserIdAndRevokedAtIsNull(alice.getId()));
        assertEquals(bobBefore, refreshTokenRepository.countByUserIdAndRevokedAtIsNull(bob.getId()));

        // Persistent token_version increment immediately invalidates Alice's existing access token; Bob stays active.
        assertTrue(userRepository.findTokenVersionById(alice.getId()).orElseThrow() >= 1L);
        assertEquals(0L, userRepository.findTokenVersionById(bob.getId()).orElseThrow());
        mockMvc.perform(get("/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("CORS preflight allows GET, POST, PUT, PATCH, DELETE, OPTIONS with credentials and Authorization")
    void testCorsPreflight() throws Exception {
        mockMvc.perform(options("/history")
                        .header("Origin", ALLOWED_ORIGIN)
                        .header("Access-Control-Request-Method", "PATCH")
                        .header("Access-Control-Request-Headers", "Authorization,Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGIN))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString("PUT")))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString("PATCH")))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString("DELETE")));
    }

    @Test
    @DisplayName("Nonexistent history GET/DELETE return 404, invalid path type returns 400, wrong method returns 405")
    void testExceptionHandlersAndNotFound() throws Exception {
        mockMvc.perform(get("/history/result/999999999")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/history/999999999")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/history/result/not-a-number")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("Invalid value")));

        // Unauthenticated PUT /login is rejected by security filter chain (401)
        mockMvc.perform(put("/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        // Authenticated wrong HTTP method reaches MVC and returns 405
        mockMvc.perform(put("/login")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    @DisplayName("CORS preflight rejects disallowed origins without Access-Control-Allow-Origin")
    void testCorsDisallowedOriginRejected() throws Exception {
        mockMvc.perform(options("/history")
                        .header("Origin", EVIL_ORIGIN)
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    @DisplayName("DatabaseMigrationRunner rolls back partial DDL and version row atomically on failure")
    void testMigrationRollbackIsAtomic() {
        String version = "V999_ROLLBACK_TEST";
        String failingSql = """
                CREATE TABLE rollback_probe_table (id INTEGER PRIMARY KEY);
                THIS IS INVALID SQL SYNTAX;
                """;

        assertThrows(Exception.class, () ->
                databaseMigrationRunner.applyMigrationSql(version, "Intentional failing migration", failingSql)
        );

        assertFalse(databaseMigrationRunner.isMigrationApplied(version),
                "Failed migration version must NOT be recorded in schema_migrations");
        Integer tableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='rollback_probe_table'",
                Integer.class
        );
        assertEquals(0, tableCount, "Partial DDL must be rolled back completely");
    }

    @Test
    @DisplayName("SQLite PRAGMA foreign_keys=ON is enforced on every pooled HikariCP connection")
    void testForeignKeysEnabledOnMultiplePooledConnections() throws Exception {
        try (Connection c1 = dataSource.getConnection();
             Connection c2 = dataSource.getConnection()) {
            assertEquals(1, readForeignKeysPragma(c1), "First pooled connection must enforce foreign keys");
            assertEquals(1, readForeignKeysPragma(c2), "Second pooled connection must enforce foreign keys");
        }

        // Verify enforcement directly via invalid user_id FK insert
        assertThrows(Exception.class, () -> jdbcTemplate.update(
                "INSERT INTO refresh_tokens (user_id, token_hash, family_id, created_at, expires_at) VALUES (?, ?, ?, ?, ?)",
                99999999L, "fk-probe-hash", "fk-probe-family", "2026-12-28T00:00:00.000Z", "2027-01-04T00:00:00.000Z"
        ));
    }

    private int readForeignKeysPragma(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA foreign_keys;")) {
            assertTrue(rs.next());
            return rs.getInt(1);
        }
    }

    @Test
    @DisplayName("Refresh-token timestamps use fixed-width UTC millis and compare accurately across fractional-second boundaries")
    void testTimestampFractionalSecondBoundaries() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            // New tokens must always be formatted as 24-char yyyy-MM-dd'T'HH:mm:ss.SSS'Z'
            String storedHash = refreshTokenService.hashToken(aliceRefreshCookie.getValue());
            RefreshToken aliceTokenRow = refreshTokenRepository.findByTokenHash(storedHash).orElseThrow();
            assertTrue(aliceTokenRow.getCreatedAt().matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z"),
                    "created_at must use fixed-width UTC milliseconds: " + aliceTokenRow.getCreatedAt());
            assertTrue(aliceTokenRow.getExpiresAt().matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z"),
                    "expires_at must use fixed-width UTC milliseconds: " + aliceTokenRow.getExpiresAt());

            // Legacy variable-width '...Z' timestamp expired 1ms BEFORE now MUST NOT claim (old ASCII 'Z'>'.' bug!)
            RefreshToken legacyExpired = refreshTokenRepository.save(new RefreshToken(
                    alice.getId(), "ts-test-legacy-expired", "ts-fam-1",
                    "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z"
            ));
            assertEquals(0, refreshTokenRepository.claimForRotation(
                    legacyExpired.getId(), "2026-01-01T00:00:00.001Z", RefreshToken.REASON_ROTATED, "2026-01-01T00:00:00.001Z"
            ));

            // Legacy '...Z' timestamp expiring 500ms AFTER now MUST claim
            RefreshToken legacyValid = refreshTokenRepository.save(new RefreshToken(
                    alice.getId(), "ts-test-legacy-valid", "ts-fam-2",
                    "2025-12-31T00:00:00Z", "2030-01-01T00:00:00Z"
            ));
            assertEquals(1, refreshTokenRepository.claimForRotation(
                    legacyValid.getId(), "2029-12-31T23:59:59.500Z", RefreshToken.REASON_ROTATED, "2029-12-31T23:59:59.500Z"
            ));

            // Millisecond boundary: expires at .500Z vs now at .499Z (valid) and .501Z (expired)
            RefreshToken msValid = refreshTokenRepository.save(new RefreshToken(
                    alice.getId(), "ts-test-ms-valid", "ts-fam-3",
                    "2026-01-01T00:00:00.000Z", "2026-01-01T00:00:00.500Z"
            ));
            assertEquals(1, refreshTokenRepository.claimForRotation(
                    msValid.getId(), "2026-01-01T00:00:00.499Z", RefreshToken.REASON_ROTATED, "2026-01-01T00:00:00.499Z"
            ));

            RefreshToken msExpired = refreshTokenRepository.save(new RefreshToken(
                    alice.getId(), "ts-test-ms-expired", "ts-fam-4",
                    "2026-01-01T00:00:00.000Z", "2026-01-01T00:00:00.500Z"
            ));
            assertEquals(0, refreshTokenRepository.claimForRotation(
                    msExpired.getId(), "2026-01-01T00:00:00.501Z", RefreshToken.REASON_ROTATED, "2026-01-01T00:00:00.501Z"
            ));
        });
    }

    @Test
    @DisplayName("Simultaneous refresh requests produce exactly one rotation and one 409 conflict without revoking family")
    void testConcurrentRefreshRotation() throws Exception {
        String rawToken = aliceRefreshCookie.getValue();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<RefreshTokenService.RotatedRefreshToken> winners = new ArrayList<>();

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                        RefreshTokenService.RotatedRefreshToken rotated = refreshTokenService.rotate(rawToken);
                        synchronized (winners) {
                            winners.add(rotated);
                        }
                        successes.incrementAndGet();
                    } catch (RefreshTokenConflictException ex) {
                        conflicts.incrementAndGet();
                    } catch (Exception ex) {
                        throw new RuntimeException(ex);
                    }
                }));
            }
            ready.await();
            start.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, successes.get(), "Exactly one thread must win token rotation");
        assertEquals(1, conflicts.get(), "Second simultaneous thread must receive RefreshTokenConflictException (409)");
        assertEquals(1, winners.size());

        // Winning successor token must still rotate cleanly (family NOT revoked!)
        RefreshTokenService.RotatedRefreshToken next =
                refreshTokenService.rotate(winners.get(0).successor().rawToken());
        assertNotNull(next.successor().rawToken());
    }
}
