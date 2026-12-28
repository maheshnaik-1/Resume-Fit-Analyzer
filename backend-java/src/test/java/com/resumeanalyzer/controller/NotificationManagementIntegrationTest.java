package com.resumeanalyzer.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumeanalyzer.config.DatabaseMigrationRunner;
import com.resumeanalyzer.dto.UserLoginRequest;
import com.resumeanalyzer.entity.Notification;
import com.resumeanalyzer.entity.ResumeHistory;
import com.resumeanalyzer.entity.User;
import com.resumeanalyzer.repository.NotificationRepository;
import com.resumeanalyzer.repository.RefreshTokenRepository;
import com.resumeanalyzer.repository.ResumeHistoryRepository;
import com.resumeanalyzer.repository.UserRepository;
import com.resumeanalyzer.service.NotificationService;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:target/notification_test.db",
        "spring.datasource.driver-class-name=org.sqlite.JDBC",
        "spring.jpa.database-platform=org.hibernate.community.dialect.SQLiteDialect",
        "spring.jpa.hibernate.ddl-auto=none"
})
public class NotificationManagementIntegrationTest {

    private static final String ALICE_EMAIL = "alice@notif.test";
    private static final String BOB_EMAIL = "bob@notif.test";
    private static final String PASSWORD = "StrongPassword123!";

    @BeforeAll
    static void initIsolatedDatabase() throws Exception {
        Path dbPath = Path.of("target", "notification_test.db");
        Files.createDirectories(dbPath.getParent());
        Files.deleteIfExists(dbPath);

        String schemaSql = Files.readString(
                Path.of("src", "test", "resources", "db", "test_base_schema.sql"),
                StandardCharsets.UTF_8
        );
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
             Statement stmt = conn.createStatement()) {
            for (String statement : schemaSql.split(";")) {
                String trimmed = statement.trim();
                if (!trimmed.isEmpty()) {
                    stmt.execute(trimmed);
                }
            }
            // Seed a pre-migration legacy notification before V2 runs on Spring startup.
            stmt.execute("""
                    INSERT INTO notifications (email, message, type, is_read, created_at)
                    VALUES ('  LEGACY@NOTIF.TEST  ', 'Legacy alert', 'analysis', 0, '2026-01-01 10:00:00')
                    """);
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private ResumeHistoryRepository resumeHistoryRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private NotificationService notificationService;
    @Autowired private DatabaseMigrationRunner databaseMigrationRunner;

    private String aliceToken;
    private String bobToken;

    @BeforeEach
    void setUp() throws Exception {
        refreshTokenRepository.deleteAll();
        notificationRepository.deleteAll();
        resumeHistoryRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.save(new User("Alice", ALICE_EMAIL, passwordEncoder.encode(PASSWORD)));
        userRepository.save(new User("Bob", BOB_EMAIL, passwordEncoder.encode(PASSWORD)));

        aliceToken = loginAndGetAccessToken(ALICE_EMAIL, PASSWORD);
        bobToken = loginAndGetAccessToken(BOB_EMAIL, PASSWORD);
    }

    private String loginAndGetAccessToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UserLoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.get("accessToken").asText();
    }

    private byte[] createSamplePdfBytes() throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText("Jane Doe");
                cs.newLineAtOffset(0, -20);
                cs.showText("Skills: Java, Spring Boot, SQL, Git, Docker");
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    @DisplayName("Migration V2 applies idempotently on legacy DB and preserves existing rows")
    void testMigrationV2PreservesLegacyRowsAndIsIdempotent() throws Exception {
        Path legacyDb = Path.of("target", "notification_v2_legacy_check.db");
        Files.deleteIfExists(legacyDb);

        try {
            String schemaSql = Files.readString(
                    Path.of("src", "test", "resources", "db", "test_base_schema.sql"),
                    StandardCharsets.UTF_8
            );
            String v1Sql = Files.readString(
                    Path.of("src", "main", "resources", "db", "migration", "V1__create_refresh_tokens.sql"),
                    StandardCharsets.UTF_8
            );
            String v2Sql = Files.readString(
                    Path.of("src", "main", "resources", "db", "migration", "V2__add_notification_history_id_and_indexes.sql"),
                    StandardCharsets.UTF_8
            );

            try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + legacyDb);
                 Statement stmt = conn.createStatement()) {
                for (String s : schemaSql.split(";")) {
                    if (!s.trim().isEmpty()) stmt.execute(s.trim());
                }
                for (String s : v1Sql.split(";")) {
                    if (!s.trim().isEmpty()) stmt.execute(s.trim());
                }
                stmt.execute("""
                        INSERT INTO notifications (email, message, type, is_read, created_at)
                        VALUES ('legacy@example.com', 'Old notification 1', 'analysis', 0, '2026-01-01 09:00:00')
                        """);
                stmt.execute("""
                        INSERT INTO notifications (email, message, type, is_read, created_at)
                        VALUES ('legacy@example.com', 'Old notification 2', 'analysis', 1, '2026-01-02 09:00:00')
                        """);
                for (String s : v2Sql.split(";")) {
                    if (!s.trim().isEmpty()) stmt.execute(s.trim());
                }

                // Legacy rows preserved with NULL history_id
                try (ResultSet rs = stmt.executeQuery(
                        "SELECT COUNT(*), SUM(CASE WHEN history_id IS NULL THEN 1 ELSE 0 END) FROM notifications"
                )) {
                    assertTrue(rs.next());
                    assertEquals(2, rs.getInt(1));
                    assertEquals(2, rs.getInt(2));
                }

                // Partial unique index enforces uniqueness for non-null history_id (case-insensitive trimmed email)
                stmt.execute("""
                        INSERT INTO notifications (email, message, type, is_read, created_at, history_id)
                        VALUES ('alice@example.com', 'Linked', 'analysis', 0, '2026-10-01 10:00:00', 42)
                        """);
                assertThrows(Exception.class, () -> stmt.execute("""
                        INSERT INTO notifications (email, message, type, is_read, created_at, history_id)
                        VALUES ('  ALICE@EXAMPLE.COM ', 'Duplicate', 'analysis', 0, '2026-10-01 10:00:01', 42)
                        """));

                // Same company/role with a different history_id is allowed
                stmt.execute("""
                        INSERT INTO notifications (email, message, type, is_read, created_at, history_id)
                        VALUES ('alice@example.com', 'Linked 2', 'analysis', 0, '2026-10-01 10:05:00', 43)
                        """);
            }

            // Re-running migration runner is idempotent
            assertTrue(databaseMigrationRunner.isMigrationApplied("V1"));
            assertTrue(databaseMigrationRunner.isMigrationApplied("V2"));
            assertDoesNotThrow(() -> databaseMigrationRunner.runMigrations());
        } finally {
            Files.deleteIfExists(legacyDb);
        }
    }

    @Test
    @DisplayName("GET /notifications/page returns accurate unread_count > 10, deterministic ordering, and pagination")
    void testPaginationOrderingAndUnreadCountBeyond10() throws Exception {
        List<Notification> batch = new ArrayList<>();
        // 13 unread notifications, including 3 sharing the exact same timestamp to test id DESC tie-break.
        for (int i = 1; i <= 10; i++) {
            batch.add(new Notification(ALICE_EMAIL, "Alert " + i, "analysis", 0, String.format("2026-10-%02d 10:00:00", i)));
        }
        batch.add(new Notification(ALICE_EMAIL, "Tie A", "analysis", 0, "2026-10-20 12:00:00"));
        batch.add(new Notification(ALICE_EMAIL, "Tie B", "analysis", 0, "2026-10-20 12:00:00"));
        batch.add(new Notification(ALICE_EMAIL, "Tie C", "analysis", 0, "2026-10-20 12:00:00"));
        // Bob's notification must not affect Alice's counts.
        batch.add(new Notification(BOB_EMAIL, "Bob Alert", "analysis", 0, "2026-10-25 12:00:00"));
        notificationRepository.saveAll(batch);

        mockMvc.perform(get("/notifications/page?limit=10&offset=0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(10)))
                .andExpect(jsonPath("$.unread_count", is(13)))
                .andExpect(jsonPath("$.total_count", is(13)))
                .andExpect(jsonPath("$.has_more", is(true)))
                .andExpect(jsonPath("$.items[0].message", is("Tie C")))
                .andExpect(jsonPath("$.items[1].message", is("Tie B")))
                .andExpect(jsonPath("$.items[2].message", is("Tie A")))
                .andExpect(jsonPath("$.items[0].id").isNumber());

        mockMvc.perform(get("/notifications/page?limit=10&offset=10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andExpect(jsonPath("$.unread_count", is(13)))
                .andExpect(jsonPath("$.total_count", is(13)))
                .andExpect(jsonPath("$.has_more", is(false)))
                .andExpect(jsonPath("$.items[0].message", is("Alert 3")))
                .andExpect(jsonPath("$.items[2].message", is("Alert 1")));

        // Backward-compatible array route still works.
        mockMvc.perform(get("/notifications?limit=2&offset=0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].message", is("Tie C")));

        // Invalid pagination parameters -> 400
        mockMvc.perform(get("/notifications/page?limit=0&offset=0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/notifications/page?limit=100&offset=0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/notifications/page?limit=10&offset=-1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Individual mark-read is idempotent and updates unread_count")
    void testIndividualMarkReadAndIdempotency() throws Exception {
        Notification n1 = notificationRepository.save(new Notification(ALICE_EMAIL, "One", "analysis", 0, "2026-10-01 10:00:00"));
        notificationRepository.save(new Notification(ALICE_EMAIL, "Two", "analysis", 0, "2026-10-02 10:00:00"));

        mockMvc.perform(patch("/notifications/" + n1.getId() + "/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("Notification marked as read")))
                .andExpect(jsonPath("$.id", is(n1.getId().intValue())))
                .andExpect(jsonPath("$.is_read", is(1)))
                .andExpect(jsonPath("$.unread_count", is(1)));

        // Repeated call is idempotent.
        mockMvc.perform(patch("/notifications/" + n1.getId() + "/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.is_read", is(1)))
                .andExpect(jsonPath("$.unread_count", is(1)));
    }

    @Test
    @DisplayName("Mark all read handles mixed legacy casing and returns accurate updated_count")
    void testMarkAllReadNormalizedEmail() throws Exception {
        notificationRepository.save(new Notification("  ALICE@NOTIF.TEST ", "Legacy 1", "analysis", 0, "2026-10-01 10:00:00"));
        notificationRepository.save(new Notification(ALICE_EMAIL, "Normal 2", "analysis", 0, "2026-10-02 10:00:00"));
        notificationRepository.save(new Notification(ALICE_EMAIL, "Already Read", "analysis", 1, "2026-10-03 10:00:00"));
        notificationRepository.save(new Notification(BOB_EMAIL, "Bob Unread", "analysis", 0, "2026-10-03 10:00:00"));

        mockMvc.perform(post("/notifications/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("Notifications marked as read")))
                .andExpect(jsonPath("$.updated_count", is(2)))
                .andExpect(jsonPath("$.unread_count", is(0)));

        assertEquals(1, notificationRepository.countUnreadByNormalizedEmail(BOB_EMAIL));
    }

    @Test
    @DisplayName("Delete one and Clear all affect only authenticated user's notifications")
    void testDeleteOneAndClearAll() throws Exception {
        Notification a1 = notificationRepository.save(new Notification(ALICE_EMAIL, "A1", "analysis", 0, "2026-10-01 10:00:00"));
        notificationRepository.save(new Notification(ALICE_EMAIL, "A2", "analysis", 0, "2026-10-02 10:00:00"));
        notificationRepository.save(new Notification(BOB_EMAIL, "B1", "analysis", 0, "2026-10-02 10:00:00"));

        mockMvc.perform(delete("/notifications/" + a1.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("Notification deleted")))
                .andExpect(jsonPath("$.deleted_count", is(1)))
                .andExpect(jsonPath("$.unread_count", is(1)));

        // Second delete returns 404.
        mockMvc.perform(delete("/notifications/" + a1.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("All notifications cleared")))
                .andExpect(jsonPath("$.deleted_count", is(1)))
                .andExpect(jsonPath("$.unread_count", is(0)));

        assertEquals(0, notificationRepository.countByNormalizedEmail(ALICE_EMAIL));
        assertEquals(1, notificationRepository.countByNormalizedEmail(BOB_EMAIL));
    }

    @Test
    @DisplayName("Cross-user access returns consistent 404, invalid IDs return 400, unauthenticated returns 401")
    void testOwnershipAndSecurityRules() throws Exception {
        Notification bobNotif = notificationRepository.save(new Notification(BOB_EMAIL, "Bob Secret", "analysis", 0, "2026-10-01 10:00:00"));

        // Unauthenticated
        mockMvc.perform(get("/notifications/page")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/notifications/" + bobNotif.getId() + "/read")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/notifications/" + bobNotif.getId())).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/notifications")).andExpect(status().isUnauthorized());

        // Cross-user returns identical 404 as nonexistent ID
        mockMvc.perform(patch("/notifications/" + bobNotif.getId() + "/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail", is("Notification not found")));
        mockMvc.perform(patch("/notifications/999999/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail", is("Notification not found")));

        mockMvc.perform(delete("/notifications/" + bobNotif.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail", is("Notification not found")));

        // Verify Bob's notification is completely untouched.
        Notification reloaded = notificationRepository.findById(bobNotif.getId()).orElseThrow();
        assertEquals(0, reloaded.getIsRead());

        // Invalid non-numeric ID -> 400
        mockMvc.perform(patch("/notifications/not-a-number/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete("/notifications/not-a-number")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isBadRequest());

        // Legacy email routes still reject mismatching email with 403.
        mockMvc.perform(get("/notifications/" + BOB_EMAIL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/notifications/read/" + BOB_EMAIL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Upload saves ResumeHistory and links Notification via history_id atomically")
    void testUploadLinksHistoryId() throws Exception {
        byte[] pdfBytes = createSamplePdfBytes();
        mockMvc.perform(multipart("/upload")
                        .file(new MockMultipartFile("file", "resume.pdf", "application/pdf", pdfBytes))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .param("company", "Google")
                        .param("role", "Java Developer"))
                .andExpect(status().isOk());

        List<ResumeHistory> histories = resumeHistoryRepository.findByEmail(ALICE_EMAIL);
        assertEquals(1, histories.size());
        Long historyId = histories.get(0).getId();

        mockMvc.perform(get("/notifications/page?limit=10&offset=0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.unread_count", is(1)))
                .andExpect(jsonPath("$.items[0].history_id", is(historyId.intValue())))
                .andExpect(jsonPath("$.items[0].type", is("analysis")))
                .andExpect(jsonPath("$.items[0].is_read", is(0)));
    }

    @Test
    @DisplayName("Concurrent duplicate notifications for same history_id insert exactly once")
    void testConcurrentDuplicatePrevention() throws Exception {
        ResumeHistory history = resumeHistoryRepository.save(
                new ResumeHistory(ALICE_EMAIL, "Google", "Backend Developer", 80.0, "2026-10-05 12:00:00", "{}")
        );

        int threads = 4;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<Boolean>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < threads; i++) {
                final String emailVariant = (i % 2 == 0) ? ALICE_EMAIL : "  ALICE@NOTIF.TEST ";
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return notificationService.saveNotificationIfAbsent(new Notification(
                            emailVariant,
                            "Resume analyzed for Google - Backend Developer",
                            "analysis",
                            0,
                            "2026-10-05 12:00:00",
                            history.getId()
                    ));
                }));
            }
            ready.await();
            start.countDown();

            int insertedCount = 0;
            for (Future<Boolean> future : futures) {
                if (Boolean.TRUE.equals(future.get())) {
                    insertedCount++;
                }
            }

            assertEquals(1, insertedCount, "Exactly one concurrent duplicate notification should be inserted");
            assertEquals(1, notificationRepository.countByNormalizedEmail(ALICE_EMAIL));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("Two consecutive uploads of same company/role create distinct history IDs and linked notifications")
    void testConsecutiveSameRoleUploadsCreateDistinctLinkedRecords() throws Exception {
        byte[] pdfBytes = createSamplePdfBytes();
        mockMvc.perform(multipart("/upload")
                        .file(new MockMultipartFile("file", "v1.pdf", "application/pdf", pdfBytes))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .param("company", "Google")
                        .param("role", "Java Developer"))
                .andExpect(status().isOk());

        mockMvc.perform(multipart("/upload")
                        .file(new MockMultipartFile("file", "v2.pdf", "application/pdf", pdfBytes))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .param("company", "Google")
                        .param("role", "Java Developer"))
                .andExpect(status().isOk());

        List<ResumeHistory> histories = resumeHistoryRepository.findByEmail(ALICE_EMAIL);
        assertEquals(2, histories.size());
        assertNotEquals(histories.get(0).getId(), histories.get(1).getId());

        MvcResult pageResult = mockMvc.perform(get("/notifications/page?limit=10&offset=0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.unread_count", is(2)))
                .andReturn();

        JsonNode items = objectMapper.readTree(pageResult.getResponse().getContentAsString()).get("items");
        long firstHistoryId = items.get(0).get("history_id").asLong();
        long secondHistoryId = items.get(1).get("history_id").asLong();
        assertNotEquals(firstHistoryId, secondHistoryId);

        // Each notification resolves to its exact distinct saved analysis record.
        mockMvc.perform(get("/history/result/" + firstHistoryId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filename", is("v2.pdf")));
        mockMvc.perform(get("/history/result/" + secondHistoryId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filename", is("v1.pdf")));

        // Unauthorized access by Bob is rejected with 403.
        mockMvc.perform(get("/history/result/" + firstHistoryId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isForbidden());
        // Nonexistent ID is rejected with 404.
        mockMvc.perform(get("/history/result/999999")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Deleting an analysis removes only its exact history_id notification and preserves legacy/unrelated/other-user rows")
    void testDeleteHistoryRemovesOnlyExactLinkedNotification() throws Exception {
        ResumeHistory targetHistory = resumeHistoryRepository.save(
                new ResumeHistory(ALICE_EMAIL, "Google", "Java Developer", 60.0, "2026-10-10 10:00:00", "{\"company\":\"Google\",\"role\":\"Java Developer\"}")
        );
        ResumeHistory otherHistory = resumeHistoryRepository.save(
                new ResumeHistory(ALICE_EMAIL, "Amazon", "Cloud Engineer", 70.0, "2026-10-10 10:00:00", "{\"company\":\"Amazon\",\"role\":\"Cloud Engineer\"}")
        );
        ResumeHistory bobHistory = resumeHistoryRepository.save(
                new ResumeHistory(BOB_EMAIL, "Google", "Java Developer", 50.0, "2026-10-10 10:00:00", "{\"company\":\"Google\",\"role\":\"Java Developer\"}")
        );

        Notification targetNotif = notificationRepository.save(new Notification(
                ALICE_EMAIL, "Resume analyzed for Google - Java Developer", "analysis", 0, "2026-10-10 10:00:00", targetHistory.getId()
        ));
        Notification otherNotif = notificationRepository.save(new Notification(
                ALICE_EMAIL, "Resume analyzed for Amazon - Cloud Engineer", "analysis", 0, "2026-10-10 10:00:00", otherHistory.getId()
        ));
        // Legacy notification with NULL history_id sharing the exact same timestamp and message must NOT be deleted.
        Notification legacyNotif = notificationRepository.save(new Notification(
                ALICE_EMAIL, "Resume analyzed for Google - Java Developer", "analysis", 0, "2026-10-10 10:00:00", null
        ));
        // Bob's notification must NEVER be deleted.
        Notification bobNotif = notificationRepository.save(new Notification(
                BOB_EMAIL, "Resume analyzed for Google - Java Developer", "analysis", 0, "2026-10-10 10:00:00", bobHistory.getId()
        ));

        mockMvc.perform(delete("/history/" + targetHistory.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("History deleted successfully")));

        assertFalse(resumeHistoryRepository.findById(targetHistory.getId()).isPresent());
        assertFalse(notificationRepository.findById(targetNotif.getId()).isPresent());

        assertTrue(resumeHistoryRepository.findById(otherHistory.getId()).isPresent());
        assertTrue(notificationRepository.findById(otherNotif.getId()).isPresent());
        assertTrue(notificationRepository.findById(legacyNotif.getId()).isPresent());
        assertTrue(resumeHistoryRepository.findById(bobHistory.getId()).isPresent());
        assertTrue(notificationRepository.findById(bobNotif.getId()).isPresent());
    }

    @Test
    @DisplayName("Empty state returns clean zero counts and has_more=false")
    void testEmptyNotificationState() throws Exception {
        mockMvc.perform(get("/notifications/page?limit=10&offset=0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.unread_count", is(0)))
                .andExpect(jsonPath("$.total_count", is(0)))
                .andExpect(jsonPath("$.has_more", is(false)));
    }
}
