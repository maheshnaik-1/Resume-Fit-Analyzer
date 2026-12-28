package com.resumeanalyzer.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumeanalyzer.dto.UserLoginRequest;
import com.resumeanalyzer.entity.ResumeHistory;
import com.resumeanalyzer.entity.User;
import com.resumeanalyzer.repository.RefreshTokenRepository;
import com.resumeanalyzer.repository.ResumeHistoryRepository;
import com.resumeanalyzer.repository.UserRepository;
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

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:target/comparison_test.db",
        "spring.datasource.driver-class-name=org.sqlite.JDBC",
        "spring.jpa.database-platform=org.hibernate.community.dialect.SQLiteDialect",
        "spring.jpa.hibernate.ddl-auto=none"
})
public class HistoryComparisonIntegrationTest {

    private static final String ALICE_EMAIL = "alice@compare.test";
    private static final String BOB_EMAIL = "bob@compare.test";
    private static final String PASSWORD = "StrongPassword123!";

    @BeforeAll
    static void initIsolatedDatabase() throws Exception {
        Path dbPath = Path.of("target", "comparison_test.db");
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
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private String aliceToken;
    private String bobToken;
    private ResumeHistory aliceOlder;
    private ResumeHistory aliceNewer;
    private ResumeHistory aliceDiffRole;
    private ResumeHistory aliceMalformed;
    private ResumeHistory bobRecord;

    @BeforeEach
    void setUp() throws Exception {
        refreshTokenRepository.deleteAll();
        resumeHistoryRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.save(new User("Alice", ALICE_EMAIL, passwordEncoder.encode(PASSWORD)));
        userRepository.save(new User("Bob", BOB_EMAIL, passwordEncoder.encode(PASSWORD)));

        aliceOlder = resumeHistoryRepository.save(new ResumeHistory(
                ALICE_EMAIL, "Google", "Java Developer", 50.0, "2026-11-01 10:00:00",
                """
                {
                  "filename":"v1.pdf",
                  "company":"Google",
                  "role":"Java Developer",
                  "ats_score":50.0,
                  "job_skills":["Java","Spring Boot","SQL","Docker"],
                  "matched_skills":["Java","SQL"],
                  "missing_skills":["Spring Boot","Docker"],
                  "resume_summary":{"skills":["Java","SQL","Git"]}
                }
                """
        ));

        aliceNewer = resumeHistoryRepository.save(new ResumeHistory(
                ALICE_EMAIL, "google", "java developer", 75.0, "2026-11-10 12:00:00",
                """
                {
                  "filename":"v2.pdf",
                  "company":"google",
                  "role":"java developer",
                  "ats_score":75.0,
                  "job_skills":["Java","Spring Boot","SQL","Docker"],
                  "matched_skills":["java","Spring Boot","Docker"],
                  "missing_skills":["SQL"],
                  "resume_summary":{"skills":["Java","Spring Boot","Docker","Git"]}
                }
                """
        ));

        aliceDiffRole = resumeHistoryRepository.save(new ResumeHistory(
                ALICE_EMAIL, "Amazon", "Frontend Developer", 66.67, "2026-11-15 09:00:00",
                """
                {
                  "filename":"fe.pdf",
                  "company":"Amazon",
                  "role":"Frontend Developer",
                  "ats_score":66.67,
                  "job_skills":["React","JavaScript","CSS"],
                  "matched_skills":["React","JavaScript"],
                  "missing_skills":["CSS"],
                  "resume_summary":{"skills":["React","JavaScript"]}
                }
                """
        ));

        aliceMalformed = resumeHistoryRepository.save(new ResumeHistory(
                ALICE_EMAIL, "Meta", "Backend Engineer", 40.0, "2026-11-20 08:00:00",
                "{not-valid-json"
        ));

        bobRecord = resumeHistoryRepository.save(new ResumeHistory(
                BOB_EMAIL, "Netflix", "SRE", 90.0, "2026-11-05 10:00:00",
                """
                {
                  "filename":"bob.pdf",
                  "company":"Netflix",
                  "role":"SRE",
                  "ats_score":90.0,
                  "job_skills":["Linux","Docker"],
                  "matched_skills":["Linux","Docker"],
                  "missing_skills":[]
                }
                """
        ));

        aliceToken = loginAndGetToken(ALICE_EMAIL);
        bobToken = loginAndGetToken(BOB_EMAIL);
    }

    private String loginAndGetToken(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UserLoginRequest(email, PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        return root.get("accessToken").asText();
    }

    @Test
    @DisplayName("Unauthenticated requests to /history/compare and /dashboard-analytics return 401")
    void testUnauthenticatedRejected() throws Exception {
        mockMvc.perform(get("/history/compare")
                        .param("baseId", String.valueOf(aliceOlder.getId()))
                        .param("targetId", String.valueOf(aliceNewer.getId())))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/dashboard-analytics"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Missing or identical comparison IDs return HTTP 400")
    void testMissingOrIdenticalIdsReturn400() throws Exception {
        mockMvc.perform(get("/history/compare")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .param("baseId", String.valueOf(aliceOlder.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("targetId")));

        mockMvc.perform(get("/history/compare")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .param("targetId", String.valueOf(aliceNewer.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("baseId")));

        mockMvc.perform(get("/history/compare")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .param("baseId", String.valueOf(aliceOlder.getId()))
                        .param("targetId", String.valueOf(aliceOlder.getId())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Consistent 404 for both nonexistent and another user's analysis records")
    void testConsistent404ForMissingAndNonOwned() throws Exception {
        mockMvc.perform(get("/history/compare")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .param("baseId", String.valueOf(aliceOlder.getId()))
                        .param("targetId", "999999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail", is("History record not found")));

        // Comparing Alice's record with Bob's MUST return identical 404 (not 403)
        mockMvc.perform(get("/history/compare")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .param("baseId", String.valueOf(aliceOlder.getId()))
                        .param("targetId", String.valueOf(bobRecord.getId())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail", is("History record not found")));

        mockMvc.perform(get("/history/compare")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .param("baseId", String.valueOf(bobRecord.getId()))
                        .param("targetId", String.valueOf(aliceOlder.getId())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail", is("History record not found")));
    }

    @Test
    @DisplayName("Same-role comparison auto-orders chronologically, computes case-insensitive skill diffs, and avoids quality-improvement claims")
    void testSameRoleComparisonAutoOrdered() throws Exception {
        // Deliberately pass NEWER as baseId and OLDER as targetId to verify automatic chronological ordering
        mockMvc.perform(get("/history/compare")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .param("baseId", String.valueOf(aliceNewer.getId()))
                        .param("targetId", String.valueOf(aliceOlder.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chronologicallyReordered", is(true)))
                .andExpect(jsonPath("$.base.id", is(aliceOlder.getId().intValue())))
                .andExpect(jsonPath("$.target.id", is(aliceNewer.getId().intValue())))
                .andExpect(jsonPath("$.scoreDelta", is(25.0)))
                .andExpect(jsonPath("$.trend", is("higher")))
                .andExpect(jsonPath("$.sameCompany", is(true)))
                .andExpect(jsonPath("$.sameRole", is(true)))
                .andExpect(jsonPath("$.matchedSkillsGained", containsInAnyOrder("Spring Boot", "Docker")))
                .andExpect(jsonPath("$.matchedSkillsLost", contains("SQL")))
                .andExpect(jsonPath("$.matchedInBoth", contains("java")))
                .andExpect(jsonPath("$.stillMissing", contains("SQL")))
                .andExpect(jsonPath("$.detectedSkillsGained", containsInAnyOrder("Spring Boot", "Docker")))
                .andExpect(jsonPath("$.detectedSkillsLost", contains("SQL")))
                .andExpect(jsonPath("$.scoreDifferenceSummary", containsString("25.00 percentage points higher")))
                .andExpect(jsonPath("$.scoreDifferenceSummary", containsString("does not by itself measure overall resume quality")));
    }

    @Test
    @DisplayName("Cross-company/role comparison is allowed with clear denominator warning")
    void testDifferentRoleWarning() throws Exception {
        mockMvc.perform(get("/history/compare")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .param("baseId", String.valueOf(aliceOlder.getId()))
                        .param("targetId", String.valueOf(aliceDiffRole.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sameCompany", is(false)))
                .andExpect(jsonPath("$.sameRole", is(false)))
                .andExpect(jsonPath("$.warnings", hasItem(containsString("different required job-skill denominators"))))
                .andExpect(jsonPath("$.scoreDifferenceSummary", containsString("should not be interpreted as direct resume improvement")));
    }

    @Test
    @DisplayName("Malformed historical JSON degrades gracefully with warning instead of HTTP 500")
    void testMalformedJsonHandledGracefully() throws Exception {
        mockMvc.perform(get("/history/compare")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .param("baseId", String.valueOf(aliceOlder.getId()))
                        .param("targetId", String.valueOf(aliceMalformed.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.target.detailsAvailable", is(false)))
                .andExpect(jsonPath("$.scoreDelta", is(-10.0)))
                .andExpect(jsonPath("$.trend", is("lower")))
                .andExpect(jsonPath("$.warnings", hasItem(containsString("malformed analysis JSON"))));
    }

    @Test
    @DisplayName("GET /dashboard-analytics aggregates case-insensitive stats, chronological trend, and missing-skill coverage")
    void testDashboardAnalytics() throws Exception {
        mockMvc.perform(get("/dashboard-analytics")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overview.totalAnalyses", is(4)))
                .andExpect(jsonPath("$.overview.highestScore", is(75.0)))
                .andExpect(jsonPath("$.overview.distinctCompanies", is(3)))
                .andExpect(jsonPath("$.overview.distinctRoles", is(3)))
                .andExpect(jsonPath("$.overview.latestScore", is(40.0)))
                .andExpect(jsonPath("$.overview.scoreChangeFromFirst", is(-10.0)))
                .andExpect(jsonPath("$.atsTrend", hasSize(4)))
                .andExpect(jsonPath("$.atsTrend[0].id", is(aliceOlder.getId().intValue())))
                .andExpect(jsonPath("$.atsTrend[3].id", is(aliceMalformed.getId().intValue())))
                .andExpect(jsonPath("$.companyStats[0].count", is(2)))
                .andExpect(jsonPath("$.companyStats[0].averageScore", is(62.5)))
                .andExpect(jsonPath("$.companyStats[0].highestScore", is(75.0)))
                .andExpect(jsonPath("$.companyStats[0].latestScore", is(75.0)))
                .andExpect(jsonPath("$.skillAnalyticsCoverage.totalRecords", is(4)))
                .andExpect(jsonPath("$.skillAnalyticsCoverage.recordsWithSkillData", is(3)))
                .andExpect(jsonPath("$.skillAnalyticsCoverage.skippedMalformedOrLegacy", is(1)))
                .andExpect(jsonPath("$.topMissingSkills", hasSize(4)));

        // Bob only sees Bob's own record (isolated)
        mockMvc.perform(get("/dashboard-analytics")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overview.totalAnalyses", is(1)))
                .andExpect(jsonPath("$.overview.highestScore", is(90.0)));
    }
}
