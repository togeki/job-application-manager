package com.togeki.jobmanager.ownership;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.nio.charset.StandardCharsets;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.togeki.jobmanager.JobApplicationManagerApplication;
import com.togeki.jobmanager.user.AppUser;
import com.togeki.jobmanager.user.UserRepository;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;

import com.togeki.jobmanager.experience.ExperienceForm;
import com.togeki.jobmanager.experience.ExperienceQuestionForm;
import com.togeki.jobmanager.experience.ExperienceService;
import com.togeki.jobmanager.user.LoginUser;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.togeki.jobmanager.experience.ExperiencePostForm;
import com.togeki.jobmanager.experience.ExperiencePostQuestionForm;
import com.togeki.jobmanager.experience.ExperiencePostService;

import java.io.IOException;
import java.io.UncheckedIOException;

import java.nio.file.Files;
import java.nio.file.Path;

import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.togeki.jobmanager.attachment.AttachmentService;
import com.togeki.jobmanager.attachment.AttachmentUploadValidator;

import org.junit.jupiter.api.AfterAll;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.TransactionDefinition;

import java.awt.image.BufferedImage;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import javax.imageio.ImageIO;

import java.util.zip.ZipInputStream;

@SpringBootTest(
    classes = JobApplicationManagerApplication.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "server.address=127.0.0.1",
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3309/jobmanager_security_test?tinyInt1isBit=false",
        "spring.datasource.username=jobmanager_test",
        "spring.datasource.password=${SECURITY_TEST_DB_PASSWORD}",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true",
        "spring.devtools.restart.enabled=false",
        "JOBMANAGER_BOOTSTRAP_EMAIL=owner-a@example.test",
        "JOBMANAGER_BOOTSTRAP_PASSWORD=SyntheticTestPasswordA123"
    }
)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(
    named = "JOBMANAGER_OWNERSHIP_TEST",
    matches = "true"
)
class MultiUserIsolationIT {

    private static final String EMAIL_A =
            "owner-a@example.test";

    private static final String EMAIL_B =
            "owner-b@example.test";

    // Synthetic credentials for the isolated test database only
    private static final String PASSWORD_A =
            "SyntheticTestPasswordA123";

    private static final String PASSWORD_B =
            "SyntheticTestPasswordB123";

    private static final Pattern CSRF_INPUT =
            Pattern.compile(
                "<input\\b[^>]*\\bname=\"_csrf\"[^>]*>",
                Pattern.CASE_INSENSITIVE);

    private static final Pattern INPUT_VALUE =
            Pattern.compile("\\bvalue=\"([^\"]+)\"");

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;
    
    @Autowired
    private ExperienceService experienceService;

    @Autowired
    private PlatformTransactionManager transactionManager;
    
    @Autowired
    private ExperiencePostService experiencePostService;
    
    @Autowired
    private AttachmentService attachmentService;

    private AccountData accountA;
    private AccountData accountB;

    private LocalDate eventDate;

    // Store the IDs of records owned by one test account
    private record AccountData(
            Long userId,
            Long companyId,
            Long appId,
            Long stageId,
            Long scheduleId,
            Long todoId,
            String marker) {
    }

    @BeforeAll
    void prepareTestData() throws Exception {

        // Refuse to operate outside the dedicated test database
        assertEquals(
                "jobmanager_security_test",
                jdbc.queryForObject(
                        "SELECT DATABASE()", String.class));

        assertEquals(
                1L,
                userRepository.count(),
                "A fresh test database is required.");

        assertEquals(
                0L,
                countRows("companies"));

        assertEquals(
                0L,
                countRows("applications"));
        
        assertEquals(
                0L,
                countRows("experiences"));

        assertEquals(
                0L,
                countRows("experience_questions"));
        
        assertEquals(
                0L,
                countRows("experience_posts"));

        assertEquals(
                0L,
                countRows("experience_post_questions"));

        assertEquals(0L, countRows("notes"));

        assertEquals(0L, countRows("attachments"));

        // Account A is created by the existing UserInitializer
        AppUser userA = userRepository
                .findByEmail(EMAIL_A)
                .orElseThrow();

        // Register account B through the real HTTP endpoint
        HttpClient registrationClient = newClient();

        String registrationToken =
                csrf(registrationClient, "/register");

        HttpResponse<String> registrationResponse = post(
                registrationClient,
                "/register",
                Map.of(
                        "displayName", "Test User B",
                        "email", EMAIL_B.toUpperCase(Locale.ROOT),
                        "password", PASSWORD_B,
                        "confirmPassword", PASSWORD_B,

                        // An additional role field must not be accepted
                        "role", "ADMIN"),
                registrationToken);

        assertStatus(302, registrationResponse);

        assertTrue(
                registrationResponse.headers()
                        .firstValue("Location")
                        .orElse("")
                        .endsWith("/login?registered"));

        AppUser userB = userRepository
                .findByEmail(EMAIL_B)
                .orElseThrow();

        // Verify the stored account and BCrypt password
        assertEquals(EMAIL_B, userB.getEmail());

        assertEquals(
                "Test User B",
                userB.getDisplayName());

        assertEquals("USER", userB.getRole());

        assertNotEquals(
                PASSWORD_B,
                userB.getPasswordHash());

        assertTrue(
                passwordEncoder.matches(
                        PASSWORD_B,
                        userB.getPasswordHash()));

        // Registration must not automatically authenticate the client
        assertStatus(
                302,
                get(registrationClient, "/dashboard"));

        eventDate = LocalDate.now(
                ZoneId.of("Asia/Tokyo")).plusDays(1);

        accountA = createFixture(
                userA.getId(),
                "ISOLATION_A");

        accountB = createFixture(
                userB.getId(),
                "ISOLATION_B");

        assertEquals(2L, userRepository.count());
    }

    @AfterAll
    void cleanTestStorage() throws IOException {

        // Delete only files in this run's generated directory
        try (var files = Files.list(TEST_STORAGE_ROOT)) {

            for (Path file : files.toList()) {

                Files.deleteIfExists(file);
            }
        }

        Files.deleteIfExists(TEST_STORAGE_ROOT);
    }

    // Insert independent fixture records into the real database
    private AccountData createFixture(
            Long userId,
            String marker) {

        jdbc.update("""
                INSERT INTO companies
                    (user_id, name)
                VALUES (?, ?)
                """,
                userId,
                marker + "-COMPANY");

        Long companyId = jdbc.queryForObject("""
                SELECT id FROM companies
                WHERE user_id = ? AND name = ?
                """,
                Long.class,
                userId,
                marker + "-COMPANY");

        jdbc.update("""
                INSERT INTO applications
                    (user_id, company_id, position_name, status)
                VALUES (?, ?, ?, 'SCREENING')
                """,
                userId,
                companyId,
                marker + "-POSITION");

        Long appId = jdbc.queryForObject("""
                SELECT id FROM applications
                WHERE user_id = ? AND company_id = ?
                """,
                Long.class,
                userId,
                companyId);

        jdbc.update("""
                INSERT INTO selection_stages
                    (application_id, stage_name, sort_order, status)
                VALUES (?, ?, 10, 'PENDING')
                """,
                appId,
                marker + "-STAGE");

        Long stageId = jdbc.queryForObject("""
                SELECT id FROM selection_stages
                WHERE application_id = ?
                """,
                Long.class,
                appId);

        jdbc.update("""
                INSERT INTO schedules
                    (application_id, selection_stage_id,
                     title, event_type, start_at)
                VALUES (?, ?, ?, 'INTERVIEW', ?)
                """,
                appId,
                stageId,
                marker + "-SCHEDULE",
                eventDate.atTime(10, 0));

        Long scheduleId = jdbc.queryForObject("""
                SELECT id FROM schedules
                WHERE application_id = ?
                """,
                Long.class,
                appId);

        jdbc.update("""
                INSERT INTO todos
                    (application_id, selection_stage_id,
                     title, due_at)
                VALUES (?, ?, ?, ?)
                """,
                appId,
                stageId,
                marker + "-TODO",
                eventDate.atTime(12, 0));

        Long todoId = jdbc.queryForObject("""
                SELECT id FROM todos
                WHERE application_id = ?
                """,
                Long.class,
                appId);

        return new AccountData(
                userId,
                companyId,
                appId,
                stageId,
                scheduleId,
                todoId,
                marker);
    }

    // Create an HTTP client with its own cookie store
    private HttpClient newClient() {

        CookieManager cookies =
                new CookieManager(
                        null,
                        CookiePolicy.ACCEPT_ALL);

        return HttpClient.newBuilder()
                .cookieHandler(cookies)
                .followRedirects(
                        HttpClient.Redirect.NEVER)
                .connectTimeout(
                        Duration.ofSeconds(10))
                .build();
    }

    private URI uri(String path) {

        return URI.create(
                "http://127.0.0.1:" + port + path);
    }

    private HttpResponse<String> get(
            HttpClient client,
            String path) throws Exception {

        HttpRequest request = HttpRequest
                .newBuilder(uri(path))
                .timeout(Duration.ofSeconds(20))
                .GET()
                .build();

        return client.send(
                request,
                HttpResponse.BodyHandlers.ofString(
                        StandardCharsets.UTF_8));
    }

    private String encode(String value) {

        return URLEncoder.encode(
                value,
                StandardCharsets.UTF_8);
    }

    private HttpResponse<String> post(
            HttpClient client,
            String path,
            Map<String, String> fields,
            String csrfToken) throws Exception {

        Map<String, String> values =
                new LinkedHashMap<>(fields);

        if (csrfToken != null) {

            values.put("_csrf", csrfToken);
        }

        String body = values.entrySet()
                .stream()
                .map(entry ->
                    encode(entry.getKey()) + "="
                    + encode(entry.getValue()))
                .collect(Collectors.joining("&"));

        HttpRequest request = HttpRequest
                .newBuilder(uri(path))
                .timeout(Duration.ofSeconds(20))
                .header(
                    "Content-Type",
                    "application/x-www-form-urlencoded")
                .POST(
                    HttpRequest.BodyPublishers.ofString(body))
                .build();

        return client.send(
                request,
                HttpResponse.BodyHandlers.ofString(
                        StandardCharsets.UTF_8));
    }

    // Extract the real CSRF token rendered by Thymeleaf
    private String csrf(
            HttpClient client,
            String path) throws Exception {

        HttpResponse<String> response =
                get(client, path);

        assertStatus(200, response);

        var inputMatcher =
                CSRF_INPUT.matcher(response.body());

        assertTrue(
                inputMatcher.find(),
                "CSRF input was not found: " + path);

        var valueMatcher =
                INPUT_VALUE.matcher(inputMatcher.group());

        assertTrue(
                valueMatcher.find(),
                "CSRF token value was not found.");

        return valueMatcher.group(1);
    }

    // Authenticate through the actual HTTP login endpoint
    private HttpClient login(
            String email,
            String password) throws Exception {

        HttpClient client = newClient();

        String token = csrf(client, "/login");

        HttpResponse<String> response = post(
                client,
                "/login",
                Map.of(
                    "email", email,
                    "password", password),
                token);

        assertStatus(302, response);

        assertTrue(
                response.headers()
                        .firstValue("Location")
                        .orElse("")
                        .endsWith("/dashboard"),
                "Login did not redirect to the dashboard.");

        assertStatus(
                200,
                get(client, "/dashboard"));

        return client;
    }

    private void assertStatus(
            int expected,
            HttpResponse<String> response) {

        assertEquals(
                expected,
                response.statusCode(),
                response.uri().toString());
    }

    private long countRows(String table) {

        // Only fixed internal table names are permitted
        if (!List.of(
                "companies",
                "applications",
                "selection_stages",
                "schedules",
                "todos",
                "experiences",
                "experience_questions",
                "experience_posts",
                "experience_post_questions",
                "notes",
                "attachments").contains(table)) {

            throw new IllegalArgumentException(
                    "Unsupported table.");
        }

        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table,
                Long.class);
    }

    // Capture database contents to detect unauthorized changes
    private Map<String, List<Map<String, Object>>> snapshot() {

        Map<String, List<Map<String, Object>>> result =
                new LinkedHashMap<>();

        for (String table : List.of(
                "companies",
                "applications",
                "selection_stages",
                "schedules",
                "todos",
                "experiences",
                "experience_questions",
                "experience_posts",
                "experience_post_questions",
                "notes",
                "attachments")) {

            result.put(
                    table,
                    jdbc.queryForList(
                        "SELECT * FROM "
                        + table + " ORDER BY id"));
        }

        return result;
    }

    private void assertPageIsolation(
            HttpClient client,
            String path,
            String ownMarker,
            String foreignMarker) throws Exception {

        HttpResponse<String> response =
                get(client, path);

        assertStatus(200, response);

        assertTrue(
                response.body().contains(ownMarker),
                "Own record missing: " + path);

        assertFalse(
                response.body().contains(foreignMarker),
                "Foreign record exposed: " + path);
    }

    // Use an isolated directory for this integration test run
    private static final Path TEST_STORAGE_ROOT =
            createTestStorageRoot();

    private static Path createTestStorageRoot() {

        try {

            return Files.createTempDirectory(
                    "jobmanager-security-test-");

        } catch (IOException ex) {

            throw new UncheckedIOException(ex);
        }
    }

    @DynamicPropertySource
    static void configureTestStorage(
            DynamicPropertyRegistry registry) {

        registry.add(
                "jobmanager.storage.root",
                () -> TEST_STORAGE_ROOT.toString());
    }
    // Test 1: independent sessions, invalid password and logout
    @Test
    void authenticatesIndependentSessions() throws Exception {

        HttpClient anonymous = newClient();

        assertStatus(
                302,
                get(anonymous, "/applications"));

        HttpClient invalid = newClient();

        HttpResponse<String> failedLogin = post(
                invalid,
                "/login",
                Map.of(
                    "email", EMAIL_A,
                    "password", PASSWORD_B),
                csrf(invalid, "/login"));

        assertStatus(302, failedLogin);

        assertTrue(
                failedLogin.headers()
                        .firstValue("Location")
                        .orElse("")
                        .endsWith("/login?error"));

        HttpClient clientA =
                login(EMAIL_A, PASSWORD_A);

        HttpClient clientB =
                login(EMAIL_B, PASSWORD_B);

        assertPageIsolation(
                clientA,
                "/applications",
                accountA.marker(),
                accountB.marker());

        assertPageIsolation(
                clientB,
                "/applications",
                accountB.marker(),
                accountA.marker());

        assertStatus(
                302,
                post(
                    clientA,
                    "/logout",
                    Map.of(),
                    csrf(clientA, "/dashboard")));

        assertStatus(
                302,
                get(clientA, "/dashboard"));

        // Logging out A must not log out B
        assertStatus(
                200,
                get(clientB, "/dashboard"));
    }

    // Test 2: isolate all four workspace pages
    @Test
    void isolatesWorkspacePages() throws Exception {

        HttpClient clientA =
                login(EMAIL_A, PASSWORD_A);

        HttpClient clientB =
                login(EMAIL_B, PASSWORD_B);

        List<String> paths = List.of(
                "/dashboard",
                "/applications",
                "/calendar?date=" + eventDate,
                "/tasks?filter=all");

        for (String path : paths) {

            assertPageIsolation(
                    clientA,
                    path,
                    accountA.marker(),
                    accountB.marker());

            assertPageIsolation(
                    clientB,
                    path,
                    accountB.marker(),
                    accountA.marker());
        }

        assertPageIsolation(
                clientA,
                "/applications/" + accountA.appId(),
                accountA.marker(),
                accountB.marker());

        assertPageIsolation(
                clientB,
                "/applications/" + accountB.appId(),
                accountB.marker(),
                accountA.marker());
    }

    // Test 3: reject direct reads of another user's records
    @Test
    void rejectsForeignRecordReads() throws Exception {

        rejectForeignReads(
                login(EMAIL_A, PASSWORD_A),
                accountB);

        rejectForeignReads(
                login(EMAIL_B, PASSWORD_B),
                accountA);
    }

    private void rejectForeignReads(
            HttpClient client,
            AccountData foreign) throws Exception {

        String application =
                "/applications/" + foreign.appId();

        List<String> paths = List.of(

                "/companies/"
                    + foreign.companyId() + "/edit",

                application,

                application + "/edit",

                application + "/stages",

                application + "/stages/"
                    + foreign.stageId() + "/edit",

                application + "/schedules",

                application + "/schedules/"
                    + foreign.scheduleId() + "/edit"
        );

        for (String path : paths) {

            assertStatus(
                    404,
                    get(client, path));
        }
    }

    // Test 4: reject unauthorized write operations
    @Test
    void rejectsForeignRecordWrites() throws Exception {

        var before = snapshot();

        rejectForeignWrites(
                login(EMAIL_A, PASSWORD_A),
                accountA,
                accountB);

        rejectForeignWrites(
                login(EMAIL_B, PASSWORD_B),
                accountB,
                accountA);

        assertEquals(before, snapshot());
    }

    private void rejectForeignWrites(
            HttpClient client,
            AccountData own,
            AccountData foreign) throws Exception {

        String token =
                csrf(client, "/dashboard");

        String application =
                "/applications/" + foreign.appId();

        assertStatus(404, post(
                client,
                "/companies/" + foreign.companyId(),
                Map.of("name", "FORBIDDEN_CHANGE"),
                token));

        assertStatus(404, post(
                client,
                "/companies/"
                    + foreign.companyId() + "/delete",
                Map.of(),
                token));

        assertStatus(404, post(
                client,
                application,
                Map.of(
                    "companyId",
                    own.companyId().toString(),
                    "positionName", "FORBIDDEN_CHANGE",
                    "status", "SCREENING"),
                token));

        assertStatus(404, post(
                client,
                application + "/delete",
                Map.of(),
                token));

        assertStatus(404, post(
                client,
                application + "/detail-stages/"
                    + foreign.stageId() + "/delete",
                Map.of(),
                token));

        assertStatus(404, post(
                client,
                application + "/detail-stages/reorder",
                Map.of(
                    "stageIds",
                    foreign.stageId().toString()),
                token));

        assertStatus(404, post(
                client,
                application + "/detail-schedules/"
                    + foreign.scheduleId() + "/delete",
                Map.of(),
                token));

        assertStatus(404, post(
                client,
                "/tasks/"
                    + foreign.appId() + "/"
                    + foreign.todoId() + "/completion",
                Map.of("completed", "true"),
                token));

        assertStatus(404, post(
                client,
                "/tasks/"
                    + foreign.appId() + "/"
                    + foreign.todoId() + "/delete",
                Map.of(),
                token));

        assertStatus(404, post(
                client,
                "/tasks/save",
                Map.of(
                    "applicationId",
                    foreign.appId().toString(),
                    "todoId",
                    foreign.todoId().toString(),
                    "title", "FORBIDDEN_CHANGE"),
                token));

        assertStatus(404, post(
                client,
                "/dashboard/tasks/"
                    + foreign.appId() + "/"
                    + foreign.todoId() + "/complete",
                Map.of(),
                token));

        // Reject a foreign child ID paired with an owned parent ID
        assertStatus(404, post(
                client,
                "/applications/" + own.appId()
                    + "/todos/" + foreign.todoId()
                    + "/completion",
                Map.of("completed", "true"),
                token));

        assertStatus(404, post(
                client,
                "/applications/" + own.appId()
                    + "/detail-schedules/"
                    + foreign.scheduleId() + "/delete",
                Map.of(),
                token));

        assertStatus(404, post(
                client,
                "/applications/" + own.appId()
                    + "/detail-stages/"
                    + foreign.stageId() + "/delete",
                Map.of(),
                token));
    }

    // Test 5: reject foreign company and stage associations
    @Test
    void rejectsForeignAssociations() throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        String token =
                csrf(client, "/applications");

        var before = snapshot();

        // The application form reports a validation error
        assertStatus(200, post(
                client,
                "/applications/register",
                Map.of(
                    "companyId",
                    accountB.companyId().toString(),
                    "positionName", "FORBIDDEN_APPLICATION",
                    "status", "CONSIDERING"),
                token));

        // The task form reports an invalid stage association
        assertStatus(200, post(
                client,
                "/tasks/save",
                Map.of(
                    "applicationId",
                    accountA.appId().toString(),
                    "selectionStageId",
                    accountB.stageId().toString(),
                    "title", "FORBIDDEN_TASK"),
                token));

        // Neither request may create or modify records
        assertEquals(before, snapshot());
    }

    // Test 6: verify CSRF protection and legitimate writes
    @Test
    void enforcesCsrfProtection() throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        String path =
                "/tasks/" + accountA.appId()
                + "/" + accountA.todoId()
                + "/completion";

        var before = snapshot();

        // Even the owner cannot submit without a valid CSRF token
        assertStatus(403, post(
                client,
                path,
                Map.of("completed", "true"),
                null));

        assertStatus(403, post(
                client,
                path,
                Map.of("completed", "true"),
                "invalid-csrf-token"));

        assertEquals(before, snapshot());

        // The same operation succeeds with a valid token
        String token =
                csrf(client, "/dashboard");

        assertStatus(302, post(
                client,
                path,
                Map.of("completed", "true"),
                token));

        assertEquals(
                1,
                jdbc.queryForObject("""
                        SELECT is_completed
                        FROM todos
                        WHERE id = ?
                        """,
                        Integer.class,
                        accountA.todoId()));

        assertEquals(
                0,
                jdbc.queryForObject("""
                        SELECT is_completed
                        FROM todos
                        WHERE id = ?
                        """,
                        Integer.class,
                        accountB.todoId()));

        // Restore the fixture for the remaining tests
        assertStatus(302, post(
                client,
                path,
                Map.of("completed", "false"),
                token));
    }

    // Test 7: enforce ownership at the database level
    @Test
    void enforcesDatabaseOwnershipConstraint() {

        var before = snapshot();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("""
                        UPDATE applications
                        SET company_id = ?
                        WHERE id = ?
                        """,
                        accountB.companyId(),
                        accountA.appId()));

        assertEquals(before, snapshot());
    }

    // Reject invalid registrations without creating accounts
    @Test
    void rejectsInvalidRegistrations() throws Exception {

        HttpClient client = newClient();

        String token = csrf(client, "/register");

        long before = userRepository.count();

        String originalHash = userRepository
                .findByEmail(EMAIL_A)
                .orElseThrow()
                .getPasswordHash();

        String newEmail = "invalid@example.test";

        // Reject a duplicate email regardless of letter case
        assertStatus(200, post(
                client,
                "/register",
                Map.of(
                        "displayName", "Duplicate User",
                        "email", " " + EMAIL_A
                                .toUpperCase(Locale.ROOT) + " ",
                        "password", PASSWORD_B,
                        "confirmPassword", PASSWORD_B),
                token));

        // Reject mismatched passwords
        HttpResponse<String> mismatchResponse = post(
                client,
                "/register",
                Map.of(
                        "displayName", "Invalid User",
                        "email", newEmail,
                        "password", PASSWORD_A,
                        "confirmPassword", PASSWORD_B),
                token);

        assertStatus(200, mismatchResponse);

        // Verify that password values are not returned in HTML
        assertFalse(
                mismatchResponse.body().contains(PASSWORD_A));

        assertFalse(
                mismatchResponse.body().contains(PASSWORD_B));

        // Reject a short password
        assertStatus(200, post(
                client,
                "/register",
                Map.of(
                        "displayName", "Invalid User",
                        "email", newEmail,
                        "password", "short",
                        "confirmPassword", "short"),
                token));

        // Reject a password exceeding BCrypt's UTF-8 byte limit
        String longPassword = "漢".repeat(25);

        assertStatus(200, post(
                client,
                "/register",
                Map.of(
                        "displayName", "Invalid User",
                        "email", newEmail,
                        "password", longPassword,
                        "confirmPassword", longPassword),
                token));

        // Reject an invalid email
        assertStatus(200, post(
                client,
                "/register",
                Map.of(
                        "displayName", "Invalid User",
                        "email", "invalid-email",
                        "password", PASSWORD_A,
                        "confirmPassword", PASSWORD_A),
                token));

        // Reject an empty display name
        assertStatus(200, post(
                client,
                "/register",
                Map.of(
                        "displayName", " ",
                        "email", newEmail,
                        "password", PASSWORD_A,
                        "confirmPassword", PASSWORD_A),
                token));

        assertEquals(before, userRepository.count());

        assertFalse(
                userRepository.existsByEmail(newEmail));

        // Existing credentials must remain unchanged
        assertEquals(
                originalHash,
                userRepository.findByEmail(EMAIL_A)
                        .orElseThrow()
                        .getPasswordHash());
    }


    // Enforce CSRF protection and authenticated-user restrictions
    @Test
    void protectsRegistrationEndpoint() throws Exception {

        long before = userRepository.count();

        HttpClient anonymous = newClient();

        Map<String, String> fields = Map.of(
                "displayName", "Blocked User",
                "email", "blocked@example.test",
                "password", PASSWORD_A,
                "confirmPassword", PASSWORD_A);

        // Initialize a session without submitting its CSRF token
        csrf(anonymous, "/register");

        assertStatus(403, post(
                anonymous,
                "/register",
                fields,
                null));

        assertStatus(403, post(
                anonymous,
                "/register",
                fields,
                "invalid-csrf-token"));

        // An authenticated user must log out before registering
        HttpClient authenticated =
                login(EMAIL_A, PASSWORD_A);

        HttpResponse<String> response =
                get(authenticated, "/register");

        assertStatus(302, response);

        assertTrue(
                response.headers()
                        .firstValue("Location")
                        .orElse("")
                        .endsWith("/dashboard"));

        assertStatus(302, post(
                authenticated,
                "/register",
                fields,
                csrf(authenticated, "/dashboard")));

        assertEquals(before, userRepository.count());

        assertFalse(
                userRepository.existsByEmail(
                        "blocked@example.test"));
    }

    // Test 10: create, read, update and delete a private experience
    @Test
    void managesPrivateExperienceLifecycle()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long experienceId =
                createPrivateExperience(
                        client,
                        accountA,
                        "EXPERIENCE_CRUD");

        String path =
                experiencePath(accountA)
                + "/" + experienceId;

        // Verify the stored application and stage associations
        assertEquals(
                accountA.appId(),
                jdbc.queryForObject("""
                        SELECT application_id
                        FROM experiences
                        WHERE id = ?
                        """,
                        Long.class,
                        experienceId));

        assertEquals(
                accountA.stageId(),
                jdbc.queryForObject("""
                        SELECT selection_stage_id
                        FROM experiences
                        WHERE id = ?
                        """,
                        Long.class,
                        experienceId));

        // Verify that private content is rendered for the owner
        HttpResponse<String> page =
                get(client, applicationPath(accountA));

        assertStatus(200, page);

        assertTrue(
                page.body().contains(
                        "EXPERIENCE_CRUD-TITLE"));

        assertTrue(
                page.body().contains(
                        "EXPERIENCE_CRUD-ANSWER"));

        assertTrue(
                page.body().contains(
                        "EXPERIENCE_CRUD-REFLECTION"));

        assertEquals(
                List.of("EXPERIENCE_CRUD-QUESTION"),
                storedQuestions(experienceId));

        // Replace questions, including an empty input row
        String token =
                csrf(client, applicationPath(accountA));

        HttpResponse<String> update = post(
                client,
                path,
                Map.of(
                    "title", "EXPERIENCE_UPDATED",

                    "selectionStageId",
                    accountA.stageId().toString(),

                    "experienceType", "INTERVIEW",
                    "durationMinutes", "25",

                    "questions[0].question", "新しい質問1",
                    "questions[0].answer", "新しい回答1",

                    "questions[1].question", "",
                    "questions[1].answer", "",

                    "questions[2].question", "新しい質問2"),
                token);

        assertExperienceRedirect(accountA, update);

        assertEquals(
                "EXPERIENCE_UPDATED",
                jdbc.queryForObject("""
                        SELECT title
                        FROM experiences
                        WHERE id = ?
                        """,
                        String.class,
                        experienceId));

        assertEquals(
                List.of("新しい質問1", "新しい質問2"),
                storedQuestions(experienceId));

        // Verify question order after replacement
        assertEquals(
                List.of(10, 20),
                jdbc.queryForList("""
                        SELECT sort_order
                        FROM experience_questions
                        WHERE experience_id = ?
                        ORDER BY sort_order
                        """,
                        Integer.class,
                        experienceId));

        // The second question has no answer
        assertNull(
                jdbc.queryForObject("""
                        SELECT answer
                        FROM experience_questions
                        WHERE experience_id = ?
                          AND sort_order = 20
                        """,
                        String.class,
                        experienceId));

        // Delete the experience and all associated questions
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path + "/delete",
                    Map.of(),
                    token));

        assertEquals(
                0L,
                jdbc.queryForObject("""
                        SELECT COUNT(*)
                        FROM experiences
                        WHERE id = ?
                        """,
                        Long.class,
                        experienceId));

        assertEquals(
                0L,
                jdbc.queryForObject("""
                        SELECT COUNT(*)
                        FROM experience_questions
                        WHERE experience_id = ?
                        """,
                        Long.class,
                        experienceId));

        page = get(
                client,
                applicationPath(accountA));

        assertStatus(200, page);

        assertFalse(
                page.body().contains(
                        "EXPERIENCE_UPDATED"));
    }

    // Test 11: isolate private experiences between accounts
    @Test
    void isolatesPrivateExperiences()
            throws Exception {

        HttpClient clientA =
                login(EMAIL_A, PASSWORD_A);

        HttpClient clientB =
                login(EMAIL_B, PASSWORD_B);

        Long experienceA =
                createPrivateExperience(
                        clientA,
                        accountA,
                        "PRIVATE_EXPERIENCE_A");

        Long experienceB =
                createPrivateExperience(
                        clientB,
                        accountB,
                        "PRIVATE_EXPERIENCE_B");

        // Private records must not appear in another user's HTML
        assertPageIsolation(
                clientA,
                applicationPath(accountA),
                "PRIVATE_EXPERIENCE_A",
                "PRIVATE_EXPERIENCE_B");

        assertPageIsolation(
                clientB,
                applicationPath(accountB),
                "PRIVATE_EXPERIENCE_B",
                "PRIVATE_EXPERIENCE_A");

        assertStatus(
                404,
                get(clientA, applicationPath(accountB)));

        assertStatus(
                404,
                get(clientB, applicationPath(accountA)));

        var before = snapshot();

        // Attempt unauthorized writes in both directions
        rejectForeignExperienceWrites(
                clientA,
                accountA,
                accountB,
                experienceB);

        rejectForeignExperienceWrites(
                clientB,
                accountB,
                accountA,
                experienceA);

        assertEquals(
                before,
                snapshot(),
                "Unauthorized requests changed private data.");
    }

    // Test 12: reject invalid selection stage associations
    @Test
    void rejectsInvalidExperienceStageAssociations()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long experienceId =
                createPrivateExperience(
                        client,
                        accountA,
                        "EXPERIENCE_ASSOCIATION");

        // Create another application owned by the same user
        jdbc.update("""
                INSERT INTO applications
                    (user_id, company_id,
                     position_name, status)
                VALUES (?, ?, ?, 'SCREENING')
                """,
                accountA.userId(),
                accountA.companyId(),
                "EXPERIENCE_OTHER_APPLICATION");

        Long otherApplicationId =
                jdbc.queryForObject("""
                        SELECT id
                        FROM applications
                        WHERE user_id = ?
                          AND position_name = ?
                        """,
                        Long.class,
                        accountA.userId(),
                        "EXPERIENCE_OTHER_APPLICATION");

        jdbc.update("""
                INSERT INTO selection_stages
                    (application_id, stage_name,
                     sort_order, status)
                VALUES (?, ?, 10, 'PENDING')
                """,
                otherApplicationId,
                "EXPERIENCE_OTHER_STAGE");

        Long otherStageId =
                jdbc.queryForObject("""
                        SELECT id
                        FROM selection_stages
                        WHERE application_id = ?
                        """,
                        Long.class,
                        otherApplicationId);

        String token =
                csrf(client, applicationPath(accountA));

        var before = snapshot();

        String createPath =
                experiencePath(accountA);

        String updatePath =
                createPath + "/" + experienceId;

        for (Long invalidStageId : List.of(
                accountB.stageId(),
                otherStageId)) {

            Map<String, String> fields = Map.of(
                    "title", "INVALID_STAGE_EXPERIENCE",
                    "experienceType", "INTERVIEW",
                    "selectionStageId",
                    invalidStageId.toString());

            // Reject invalid associations during creation
            assertExperienceRedirect(
                    accountA,
                    post(
                        client,
                        createPath,
                        fields,
                        token));

            assertEquals(before, snapshot());

            HttpResponse<String> createError =
                    get(
                        client,
                        applicationPath(accountA));

            assertStatus(200, createError);

            assertTrue(
                    createError.body().contains(
                        "選択した選考ステップが正しくありません。"));

            // Reject invalid associations during updates
            assertExperienceRedirect(
                    accountA,
                    post(
                        client,
                        updatePath,
                        fields,
                        token));

            assertEquals(before, snapshot());

            HttpResponse<String> updateError =
                    get(
                        client,
                        applicationPath(accountA));

            assertStatus(200, updateError);

            assertTrue(
                    updateError.body().contains(
                        "選択した選考ステップが正しくありません。"));
        }

        // Remove the temporary fixture after verification
        jdbc.update("""
                DELETE FROM selection_stages
                WHERE id = ?
                """,
                otherStageId);

        jdbc.update("""
                DELETE FROM applications
                WHERE id = ?
                """,
                otherApplicationId);
    }

    // Test 13: validate experience forms and restrict field binding
    @Test
    void validatesExperienceForms()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        String path =
                experiencePath(accountA);

        String token =
                csrf(client, applicationPath(accountA));

        var before = snapshot();

        // Reject a missing title without a related stage
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path,
                    Map.of(
                        "content",
                        "MISSING_TITLE_MARKER"),
                    token));

        assertEquals(before, snapshot());

        HttpResponse<String> errorPage =
                get(client, applicationPath(accountA));

        assertStatus(200, errorPage);

        assertTrue(
                errorPage.body().contains(
                        "タイトルを入力してください。"));

        // Submitted input must survive the validation redirect
        assertTrue(
                errorPage.body().contains(
                        "MISSING_TITLE_MARKER"));

        // Reject an answer without a corresponding question
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path,
                    Map.of(
                        "title", "INVALID_ANSWER",
                        "questions[0].answer",
                        "Answer without a question"),
                    token));

        assertEquals(before, snapshot());

        // Reject an invalid duration
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path,
                    Map.of(
                        "title", "INVALID_DURATION",
                        "durationMinutes", "0"),
                    token));

        assertEquals(before, snapshot());

        // Reject an unsupported experience type
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path,
                    Map.of(
                        "title", "INVALID_TYPE",
                        "experienceType", "INVALID"),
                    token));

        assertEquals(before, snapshot());

        // Reject an excessively long question
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path,
                    Map.of(
                        "title", "INVALID_QUESTION_LENGTH",
                        "questions[0].question",
                        "x".repeat(2001)),
                    token));

        assertEquals(before, snapshot());

        // Submit additional fields that must not be bound
        Map<String, String> injected =
                new LinkedHashMap<>();

        injected.put(
                "title",
                "EXPERIENCE_BINDING_TEST");

        injected.put(
                "experienceType",
                "INTERVIEW");

        injected.put(
                "applicationId",
                accountB.appId().toString());

        injected.put(
                "userId",
                accountB.userId().toString());

        injected.put(
                "isPublic",
                "true");

        injected.put(
                "questions[0].id",
                "999999");

        injected.put(
                "questions[0].question",
                "<script>PRIVATE_XSS_MARKER</script>");

        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path,
                    injected,
                    token));

        Long experienceId =
                jdbc.queryForObject("""
                        SELECT id
                        FROM experiences
                        WHERE application_id = ?
                          AND title = ?
                        """,
                        Long.class,
                        accountA.appId(),
                        "EXPERIENCE_BINDING_TEST");

        // The injected application ID must be ignored
        assertEquals(
                0L,
                jdbc.queryForObject("""
                        SELECT COUNT(*)
                        FROM experiences
                        WHERE application_id = ?
                          AND title = ?
                        """,
                        Long.class,
                        accountB.appId(),
                        "EXPERIENCE_BINDING_TEST"));

        // The injected question ID must not be used
        assertNotEquals(
                999999L,
                jdbc.queryForObject("""
                        SELECT id
                        FROM experience_questions
                        WHERE experience_id = ?
                        """,
                        Long.class,
                        experienceId));

        // User text must be escaped in the rendered HTML
        HttpResponse<String> page =
                get(client, applicationPath(accountA));

        assertStatus(200, page);

        assertTrue(
                page.body().contains(
                        "PRIVATE_XSS_MARKER"));

        assertFalse(
                page.body().contains(
                        "<script>PRIVATE_XSS_MARKER</script>"));
    }

    // Test 14: require CSRF tokens for all experience writes
    @Test
    void protectsExperienceWritesWithCsrf()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long experienceId =
                createPrivateExperience(
                        client,
                        accountA,
                        "EXPERIENCE_CSRF");

        String createPath =
                experiencePath(accountA);

        String updatePath =
                createPath + "/" + experienceId;

        String deletePath =
                updatePath + "/delete";

        Map<String, String> fields = Map.of(
                "title", "CSRF_FORBIDDEN_EXPERIENCE",
                "experienceType", "INTERVIEW");

        var before = snapshot();

        // Reject writes without CSRF tokens
        assertStatus(
                403,
                post(
                    client,
                    createPath,
                    fields,
                    null));

        assertStatus(
                403,
                post(
                    client,
                    updatePath,
                    fields,
                    null));

        assertStatus(
                403,
                post(
                    client,
                    deletePath,
                    Map.of(),
                    null));

        // Reject writes with invalid CSRF tokens
        assertStatus(
                403,
                post(
                    client,
                    createPath,
                    fields,
                    "invalid-csrf-token"));

        assertStatus(
                403,
                post(
                    client,
                    updatePath,
                    fields,
                    "invalid-csrf-token"));

        assertStatus(
                403,
                post(
                    client,
                    deletePath,
                    Map.of(),
                    "invalid-csrf-token"));

        assertEquals(
                before,
                snapshot(),
                "Invalid CSRF requests changed experience data.");

        // Confirm that a valid CSRF token allows the owner to update
        String token =
                csrf(client, applicationPath(accountA));

        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    updatePath,
                    Map.of(
                        "title", "EXPERIENCE_CSRF_UPDATED",
                        "experienceType", "INTERVIEW"),
                    token));

        assertEquals(
                "EXPERIENCE_CSRF_UPDATED",
                jdbc.queryForObject("""
                        SELECT title
                        FROM experiences
                        WHERE id = ?
                        """,
                        String.class,
                        experienceId));
    }

    // Test 15: roll back experience and question changes together
    @Test
    void rollsBackExperienceChangesOnDatabaseFailure()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long experienceId =
                createPrivateExperience(
                        client,
                        accountA,
                        "EXPERIENCE_ROLLBACK");

        var before = snapshot();

        // Use the real account principal for a direct service test
        AppUser account =
                userRepository.findByEmail(EMAIL_A)
                        .orElseThrow();

        LoginUser principal =
                new LoginUser(account);

        var previousContext =
                SecurityContextHolder.getContext();

        var testContext =
                SecurityContextHolder.createEmptyContext();

        testContext.setAuthentication(
                UsernamePasswordAuthenticationToken
                        .authenticated(
                            principal,
                            null,
                            principal.getAuthorities()));

        SecurityContextHolder.setContext(testContext);

        try {

            TransactionTemplate transaction =
                    new TransactionTemplate(
                            transactionManager);

            assertThrows(
                DataIntegrityViolationException.class,
                () -> transaction.executeWithoutResult(
                    status -> {

                        // Insert a new experience and its question
                        experienceService.create(
                            accountA.appId(),
                            experienceForm(
                                "ROLLBACK_NEW_EXPERIENCE",
                                "ROLLBACK_NEW_QUESTION"));

                        // Update an existing experience and replace
                        // its question list inside the same transaction
                        experienceService.update(
                            accountA.appId(),
                            experienceId,
                            experienceForm(
                                "ROLLBACK_UPDATED_EXPERIENCE",
                                "ROLLBACK_UPDATED_QUESTION"));

                        // Verify the updated question is visible
                        // inside the active transaction
                        assertEquals(
                            List.of(
                                "ROLLBACK_UPDATED_QUESTION"),
                            storedQuestions(experienceId));

                        // Trigger the unique question order constraint
                        jdbc.update("""
                            INSERT INTO experience_questions
                                (experience_id, question, sort_order)
                            VALUES (?, ?, 10)
                            """,
                            experienceId,
                            "DUPLICATE_QUESTION_ORDER");
                    }));

        } finally {

            // Restore the original security context
            SecurityContextHolder.setContext(
                    previousContext);
        }

        // All changes must be rolled back
        assertEquals(
                before,
                snapshot(),
                "Experience changes were not rolled back.");

        assertEquals(
                List.of(
                    "EXPERIENCE_ROLLBACK-QUESTION"),
                storedQuestions(experienceId));
    }

    // Test 16: manage the full anonymous sharing lifecycle
    @Test
    void managesAnonymousSharingLifecycle()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long experienceId = createPrivateExperience(
                client,
                accountA,
                "SHARE_LIFECYCLE");

        String path = sharePath(
                accountA, experienceId);

        var originalPrivate = privateData(experienceId);

        var beforePreview = snapshot();

        SharePreviewPage preview = prepareSharePreview(
                client,
                accountA,
                experienceId,
                shareFields(
                    "PUBLIC_INTERVIEW",
                    "PUBLIC_QUESTION"));

        // A preview must not persist any data
        assertEquals(beforePreview, snapshot());

        assertEquals(0L, postCount(experienceId));

        assertTrue(preview.html().contains(
                "PUBLIC_QUESTION"));

        assertFalse(preview.html().contains(
                "UNSELECTED_PRIVATE_QUESTION"));

        assertFalse(preview.html().contains(
                "SHARE_LIFECYCLE-ANSWER"));

        assertFalse(preview.html().contains(
                "SHARE_LIFECYCLE-CONTENT"));

        assertFalse(preview.html().contains(
                "SHARE_LIFECYCLE-REFLECTION"));

        publishShare(
                client,
                accountA,
                experienceId,
                preview);

        assertEquals(1L, postCount(experienceId));

        var originalPost = storedPost(experienceId);

        String originalPublicId =
                (String) originalPost.get("public_id");

        assertEquals(
                "株式会社abc",
                originalPost.get("company_name_normalized"));

        assertEquals(
                "example.co.jp",
                originalPost.get("company_domain"));

        assertEquals(
                "2026-12-01",
                originalPost.get("experienced_month").toString());

        assertNull(originalPost.get("content"));
        assertNull(originalPost.get("advice"));
        assertNull(originalPost.get("result"));

        assertEquals(
                List.of("PUBLIC_QUESTION"),
                storedPostQuestions(experienceId));

        // Publishing must not change the private source
        assertEquals(
                originalPrivate,
                privateData(experienceId));

        // Edit the private experience
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    experiencePath(accountA)
                        + "/" + experienceId,
                    Map.of(
                        "title", "PRIVATE_EDITED_TITLE",
                        "experienceType", "INTERVIEW",
                        "questions[0].question",
                            "PRIVATE_EDITED_QUESTION",
                        "questions[0].answer",
                            "PRIVATE_EDITED_ANSWER"),
                    csrf(client, applicationPath(accountA))));

        // Published content must remain unchanged
        assertEquals(
                originalPost,
                storedPost(experienceId));

        assertEquals(
                List.of("PUBLIC_QUESTION"),
                storedPostQuestions(experienceId));

        var editedPrivate = privateData(experienceId);

        SharePreviewPage updatedPreview =
                prepareSharePreview(
                    client,
                    accountA,
                    experienceId,
                    shareFields(
                        "UPDATED_PUBLIC_TITLE",
                        "UPDATED_PUBLIC_QUESTION"));

        publishShare(
                client,
                accountA,
                experienceId,
                updatedPreview);

        assertEquals(
                originalPublicId,
                storedPost(experienceId).get("public_id"));

        assertEquals(
                "UPDATED_PUBLIC_TITLE",
                storedPost(experienceId).get("title"));

        assertEquals(
                List.of("UPDATED_PUBLIC_QUESTION"),
                storedPostQuestions(experienceId));

        assertEquals(
                editedPrivate,
                privateData(experienceId));

        Long oldPostId = ((Number)
                originalPost.get("id")).longValue();

        // Withdraw the post while keeping the private experience
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path + "/withdraw",
                    Map.of(),
                    csrf(client, applicationPath(accountA))));

        assertEquals(0L, postCount(experienceId));

        assertEquals(
                0L,
                jdbc.queryForObject("""
                    SELECT COUNT(*)
                    FROM experience_post_questions
                    WHERE post_id = ?
                    """,
                    Long.class,
                    oldPostId));

        assertEquals(
                editedPrivate,
                privateData(experienceId));

        // Republishing must create a new public identifier
        SharePreviewPage republish =
                prepareSharePreview(
                    client,
                    accountA,
                    experienceId,
                    shareFields(
                        "REPUBLISHED_TITLE",
                        "REPUBLISHED_QUESTION"));

        publishShare(
                client,
                accountA,
                experienceId,
                republish);

        assertNotEquals(
                originalPublicId,
                storedPost(experienceId).get("public_id"));

        Long newPostId = ((Number)
                storedPost(experienceId).get("id"))
                .longValue();

        // Deleting the source removes both private and shared data
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    experiencePath(accountA)
                        + "/" + experienceId + "/delete",
                    Map.of(),
                    csrf(client, applicationPath(accountA))));

        assertEquals(0L, postCount(experienceId));

        assertEquals(
                List.of(List.of(), List.of()),
                privateData(experienceId));

        assertEquals(
                0L,
                jdbc.queryForObject("""
                    SELECT COUNT(*)
                    FROM experience_post_questions
                    WHERE post_id = ?
                    """,
                    Long.class,
                    newPostId));
    }

    // Test 17: enforce preview tokens and exact publication content
    @Test
    void protectsSharePublicationTokens()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long experienceId = createPrivateExperience(
                client,
                accountA,
                "SHARE_TOKEN");

        String path =
                sharePath(accountA, experienceId);

        String csrfToken =
                csrf(client, applicationPath(accountA));

        var before = snapshot();

        // Attempt publication without a preview
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path + "/publish",
                    Map.of(
                        "confirmed", "true",
                        "title", "BYPASS_PREVIEW"),
                    csrfToken));

        assertEquals(before, snapshot());

        // Consume the redirect and its flash attributes
        assertStatus(
                200,
                get(client, applicationPath(accountA)));

        SharePreviewPage first = prepareSharePreview(
                client,
                accountA,
                experienceId,
                shareFields(
                    "APPROVED_TITLE",
                    "APPROVED_QUESTION"));

        // A forged token must not publish anything
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path + "/publish",
                    Map.of(
                        "token", "forged-token",
                        "confirmed", "true"),
                    csrfToken));

        assertEquals(before, snapshot());

        // Consume the redirect and its flash attributes
        assertStatus(
                200,
                get(client, applicationPath(accountA)));

        // A real token without consent must not publish
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path + "/publish",
                    Map.of(
                        "token", first.token(),
                        "confirmed", "false"),
                    csrfToken));

        assertEquals(before, snapshot());

        // Consume the redirect and its flash attributes
        assertStatus(
                200,
                get(client, applicationPath(accountA)));

        // The consumed token must no longer be usable
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path + "/publish",
                    Map.of(
                        "token", first.token(),
                        "confirmed", "true"),
                    csrfToken));

        assertEquals(before, snapshot());

        // Consume the redirect and its flash attributes
        assertStatus(
                200,
                get(client, applicationPath(accountA)));

        SharePreviewPage approved = prepareSharePreview(
                client,
                accountA,
                experienceId,
                shareFields(
                    "APPROVED_TITLE",
                    "APPROVED_QUESTION"));

        // Inject extra fields into the final publication request
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path + "/publish",
                    Map.of(
                        "token", approved.token(),
                        "confirmed", "true",
                        "title", "TAMPERED_TITLE",
                        "companyName", "TAMPERED_COMPANY",
                        "content", "TAMPERED_CONTENT",
                        "questions[0].question",
                            "TAMPERED_QUESTION",
                        "userId", accountB.userId().toString(),
                        "experienceId", "999999"),
                    csrfToken));

        assertEquals(1L, postCount(experienceId));

        assertEquals(
                "APPROVED_TITLE",
                storedPost(experienceId).get("title"));

        assertEquals(
                "株式会社ＡＢＣ",
                storedPost(experienceId).get("company_name"));

        assertNull(
                storedPost(experienceId).get("content"));

        assertEquals(
                List.of("APPROVED_QUESTION"),
                storedPostQuestions(experienceId));

        // Follow the successful publication redirect
        HttpResponse<String> successPage =
                get(client, applicationPath(accountA));

        assertStatus(200, successPage);

        assertTrue(
                successPage.body().contains(
                        "選考体験を匿名で共有しました。"),
                "Publication success message was not rendered.");

        var published = snapshot();

        // A successful publication consumes the token
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path + "/publish",
                    Map.of(
                        "token", approved.token(),
                        "confirmed", "true"),
                    csrfToken));

        assertEquals(published, snapshot());

        HttpResponse<String> replayPage =
                get(client, applicationPath(accountA));

        assertStatus(200, replayPage);

        assertTrue(
                replayPage.body().contains(
                    "共有内容の確認期限が切れたか、無効になりました。"),
                "Expired or consumed preview message was not rendered.");
    }

    // Test 18: invalidate previews when editing or cancelling
    @Test
    void invalidatesAbandonedSharePreviews()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long experienceId = createPrivateExperience(
                client,
                accountA,
                "SHARE_CANCEL");

        String path =
                sharePath(accountA, experienceId);

        var before = snapshot();

        SharePreviewPage first = prepareSharePreview(
                client,
                accountA,
                experienceId,
                shareFields(
                    "BACK_EDITOR_TITLE",
                    "BACK_EDITOR_QUESTION"));

        String csrfToken =
                csrf(client, applicationPath(accountA));

        // Return to the editor and restore submitted values
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path + "/back",
                    Map.of("token", first.token()),
                    csrfToken));

        HttpResponse<String> editor =
                get(client, applicationPath(accountA));

        assertStatus(200, editor);

        assertTrue(editor.body().contains(
                "id=\"experienceShareEditor\""));

        assertTrue(editor.body().contains(
                "BACK_EDITOR_QUESTION"));

        // The old preview cannot be published after going back
        publishShare(
                client,
                accountA,
                experienceId,
                first);

        assertEquals(before, snapshot());

        SharePreviewPage second = prepareSharePreview(
                client,
                accountA,
                experienceId,
                shareFields(
                    "CANCEL_TITLE",
                    "CANCEL_QUESTION"));

        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path + "/cancel",
                    Map.of("token", second.token()),
                    csrfToken));

        publishShare(
                client,
                accountA,
                experienceId,
                second);

        assertEquals(before, snapshot());

        SharePreviewPage third = prepareSharePreview(
                client,
                accountA,
                experienceId,
                shareFields(
                    "OLD_PREVIEW_TITLE",
                    "OLD_PREVIEW_QUESTION"));

        // Opening the sharing editor invalidates pending previews
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path + "/edit",
                    Map.of(),
                    csrfToken));

        publishShare(
                client,
                accountA,
                experienceId,
                third);

        assertEquals(before, snapshot());

        SharePreviewPage fourth = prepareSharePreview(
                client,
                accountA,
                experienceId,
                shareFields(
                    "REPLACED_PREVIEW_TITLE",
                    "REPLACED_PREVIEW_QUESTION"));

        // A newer preview replaces the previous session preview
        SharePreviewPage latest = prepareSharePreview(
                client,
                accountA,
                experienceId,
                shareFields(
                    "LATEST_PREVIEW_TITLE",
                    "LATEST_PREVIEW_QUESTION"));

        publishShare(
                client,
                accountA,
                experienceId,
                fourth);

        assertEquals(before, snapshot());

        publishShare(
                client,
                accountA,
                experienceId,
                latest);

        assertEquals(1L, postCount(experienceId));

        assertEquals(
                "LATEST_PREVIEW_TITLE",
                storedPost(experienceId).get("title"));
    }

    // Test 19: isolate sharing operations between accounts
    @Test
    void rejectsForeignSharingOperations()
            throws Exception {

        HttpClient clientA =
                login(EMAIL_A, PASSWORD_A);

        HttpClient clientB =
                login(EMAIL_B, PASSWORD_B);

        Long experienceA = createPrivateExperience(
                clientA,
                accountA,
                "SHARE_OWNER_A");

        Long experienceB = createPrivateExperience(
                clientB,
                accountB,
                "SHARE_OWNER_B");

        Long anotherExperienceA = createPrivateExperience(
                clientA,
                accountA,
                "SHARE_ANOTHER_A");

        // Publish an existing snapshot belonging to B
        SharePreviewPage previewB = prepareSharePreview(
                clientB,
                accountB,
                experienceB,
                shareFields(
                    "OWNER_B_PUBLIC_TITLE",
                    "OWNER_B_PUBLIC_QUESTION"));

        publishShare(
                clientB,
                accountB,
                experienceB,
                previewB);

        SharePreviewPage previewA = prepareSharePreview(
                clientA,
                accountA,
                experienceA,
                shareFields(
                    "OWNER_A_PUBLIC_TITLE",
                    "OWNER_A_PUBLIC_QUESTION"));

        String csrfA =
                csrf(clientA, applicationPath(accountA));

        String csrfB =
                csrf(clientB, applicationPath(accountB));

        var before = snapshot();

        // A must not manage B's snapshot, and vice versa
        rejectForeignShareActions(
                clientA,
                sharePath(accountB, experienceB),
                previewA.token(),
                csrfA);

        rejectForeignShareActions(
                clientB,
                sharePath(accountA, experienceA),
                previewA.token(),
                csrfB);

        // Mix an owned application ID with a foreign experience ID
        rejectForeignShareActions(
                clientA,
                sharePath(accountA, experienceB),
                previewA.token(),
                csrfA);

        assertEquals(before, snapshot());

        // B cannot use A's token for B's own experience
        assertExperienceRedirect(
                accountB,
                post(
                    clientB,
                    sharePath(accountB, experienceB)
                        + "/publish",
                    Map.of(
                        "token", previewA.token(),
                        "confirmed", "true"),
                    csrfB));

        assertEquals(before, snapshot());

        // A cannot use the token for another experience of A
        assertExperienceRedirect(
                accountA,
                post(
                    clientA,
                    sharePath(accountA, anotherExperienceA)
                        + "/publish",
                    Map.of(
                        "token", previewA.token(),
                        "confirmed", "true"),
                    csrfA));

        assertEquals(before, snapshot());

        // The legitimate owner can still publish the original preview
        publishShare(
                clientA,
                accountA,
                experienceA,
                previewA);

        assertEquals(
                "OWNER_A_PUBLIC_TITLE",
                storedPost(experienceA).get("title"));

        assertEquals(
                "OWNER_B_PUBLIC_TITLE",
                storedPost(experienceB).get("title"));

        assertEquals(
                0L,
                postCount(anotherExperienceA));
    }

    // Exercise all sharing endpoints with a foreign record ID
    private void rejectForeignShareActions(
            HttpClient client,
            String path,
            String token,
            String csrfToken)
            throws Exception {

        assertStatus(404, post(
                client,
                path + "/edit",
                Map.of(),
                csrfToken));

        assertStatus(404, post(
                client,
                path + "/preview",
                shareFields(
                    "FORBIDDEN_SHARE_TITLE",
                    "FORBIDDEN_SHARE_QUESTION"),
                csrfToken));

        assertStatus(404, post(
                client,
                path + "/publish",
                Map.of(
                    "token", token,
                    "confirmed", "true"),
                csrfToken));

        assertStatus(404, post(
                client,
                path + "/back",
                Map.of("token", token),
                csrfToken));

        assertStatus(404, post(
                client,
                path + "/cancel",
                Map.of("token", token),
                csrfToken));

        assertStatus(404, post(
                client,
                path + "/withdraw",
                Map.of(),
                csrfToken));
    }

    // Test 20: protect every sharing POST endpoint with CSRF
    @Test
    void enforcesSharingCsrfProtection()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long experienceId = createPrivateExperience(
                client,
                accountA,
                "SHARE_CSRF");

        String path =
                sharePath(accountA, experienceId);

        SharePreviewPage preview = prepareSharePreview(
                client,
                accountA,
                experienceId,
                shareFields(
                    "CSRF_APPROVED_TITLE",
                    "CSRF_APPROVED_QUESTION"));

        var before = snapshot();

        Map<String, Map<String, String>> requests =
                Map.of(
                    "/edit", Map.of(),

                    "/preview",
                    shareFields(
                        "CSRF_FORBIDDEN_TITLE",
                        "CSRF_FORBIDDEN_QUESTION"),

                    "/publish",
                    Map.of(
                        "token", preview.token(),
                        "confirmed", "true"),

                    "/back",
                    Map.of("token", preview.token()),

                    "/cancel",
                    Map.of("token", preview.token()),

                    "/withdraw", Map.of());

        for (var entry : requests.entrySet()) {

            // Reject missing CSRF tokens
            assertStatus(
                    403,
                    post(
                        client,
                        path + entry.getKey(),
                        entry.getValue(),
                        null));

            // Reject invalid CSRF tokens
            assertStatus(
                    403,
                    post(
                        client,
                        path + entry.getKey(),
                        entry.getValue(),
                        "invalid-csrf-token"));
        }

        assertEquals(before, snapshot());

        // Rejected requests must not consume the valid preview
        publishShare(
                client,
                accountA,
                experienceId,
                preview);

        assertEquals(1L, postCount(experienceId));

        assertEquals(
                "CSRF_APPROVED_TITLE",
                storedPost(experienceId).get("title"));

        // Verify withdrawal of an existing post is protected
        var published = snapshot();

        assertStatus(403, post(
                client,
                path + "/withdraw",
                Map.of(),
                null));

        assertStatus(403, post(
                client,
                path + "/withdraw",
                Map.of(),
                "invalid-csrf-token"));

        assertEquals(published, snapshot());

        // The legitimate withdrawal still succeeds
        assertExperienceRedirect(
                accountA,
                post(
                    client,
                    path + "/withdraw",
                    Map.of(),
                    csrf(client, applicationPath(accountA))));

        assertEquals(0L, postCount(experienceId));
    }

    // Test 21: reject stale previews across independent sessions
    @Test
    void rejectsStaleSharingPreviews()
            throws Exception {

        HttpClient firstClient =
                login(EMAIL_A, PASSWORD_A);

        HttpClient secondClient =
                login(EMAIL_A, PASSWORD_A);

        Long experienceId = createPrivateExperience(
                firstClient,
                accountA,
                "SHARE_STALE");

        SharePreviewPage initial = prepareSharePreview(
                firstClient,
                accountA,
                experienceId,
                shareFields(
                    "ORIGINAL_POST_TITLE",
                    "ORIGINAL_POST_QUESTION"));

        publishShare(
                firstClient,
                accountA,
                experienceId,
                initial);

        // Both sessions prepare changes to the same snapshot
        SharePreviewPage firstUpdate =
                prepareSharePreview(
                    firstClient,
                    accountA,
                    experienceId,
                    shareFields(
                        "FIRST_UPDATE_TITLE",
                        "FIRST_UPDATE_QUESTION"));

        SharePreviewPage secondUpdate =
                prepareSharePreview(
                    secondClient,
                    accountA,
                    experienceId,
                    shareFields(
                        "SECOND_UPDATE_TITLE",
                        "SECOND_UPDATE_QUESTION"));

        publishShare(
                secondClient,
                accountA,
                experienceId,
                secondUpdate);

        assertEquals(
                "SECOND_UPDATE_TITLE",
                storedPost(experienceId).get("title"));

        var latest = snapshot();

        // The older preview must not overwrite the newer content
        publishShare(
                firstClient,
                accountA,
                experienceId,
                firstUpdate);

        assertEquals(latest, snapshot());

        HttpResponse<String> conflictPage =
                get(
                    firstClient,
                    applicationPath(accountA));

        assertStatus(200, conflictPage);

        assertTrue(conflictPage.body().contains(
                "共有内容が変更されました。"));

        // Prepare another update, then withdraw from another session
        SharePreviewPage beforeWithdrawal =
                prepareSharePreview(
                    firstClient,
                    accountA,
                    experienceId,
                    shareFields(
                        "STALE_WITHDRAWN_TITLE",
                        "STALE_WITHDRAWN_QUESTION"));

        String path = sharePath(
                accountA, experienceId);

        assertExperienceRedirect(
                accountA,
                post(
                    secondClient,
                    path + "/withdraw",
                    Map.of(),
                    csrf(secondClient,
                        applicationPath(accountA))));

        assertEquals(0L, postCount(experienceId));

        var withdrawn = snapshot();

        // An update preview must not republish a withdrawn post
        publishShare(
                firstClient,
                accountA,
                experienceId,
                beforeWithdrawal);

        assertEquals(withdrawn, snapshot());

        assertEquals(0L, postCount(experienceId));
    }

    // Test 22: roll back shared and private data atomically
    @Test
    void rollsBackSharingTransactions()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long experienceId = createPrivateExperience(
                client,
                accountA,
                "SHARE_ROLLBACK");

        AppUser account =
                userRepository.findByEmail(EMAIL_A)
                        .orElseThrow();

        LoginUser principal =
                new LoginUser(account);

        var previousContext =
                SecurityContextHolder.getContext();

        var testContext =
                SecurityContextHolder.createEmptyContext();

        testContext.setAuthentication(
                UsernamePasswordAuthenticationToken
                        .authenticated(
                            principal,
                            null,
                            principal.getAuthorities()));

        SecurityContextHolder.setContext(testContext);

        try {

            TransactionTemplate transaction =
                    new TransactionTemplate(
                            transactionManager);

            var beforePublication = snapshot();

            // Prepare a preview without persisting it
            var preview =
                    experiencePostService.preparePreview(
                        accountA.appId(),
                        experienceId,
                        postForm(
                            "ROLLBACK_PUBLIC_TITLE",
                            "ROLLBACK_PUBLIC_QUESTION"));

            assertEquals(
                    beforePublication,
                    snapshot());

            // Fail after the snapshot and its questions are inserted
            assertThrows(
                DataIntegrityViolationException.class,
                () -> transaction.executeWithoutResult(
                    status -> {

                        experiencePostService.publish(
                            accountA.appId(),
                            experienceId,
                            preview,
                            true);

                        assertEquals(
                            List.of("ROLLBACK_PUBLIC_QUESTION"),
                            storedPostQuestions(experienceId));

                        Long postId = ((Number)
                            storedPost(experienceId).get("id"))
                            .longValue();

                        // Violate the unique question order constraint
                        jdbc.update("""
                            INSERT INTO experience_post_questions
                                (post_id, question, sort_order)
                            VALUES (?, ?, 10)
                            """,
                            postId,
                            "DUPLICATE_SHARED_ORDER");
                    }));

            assertEquals(
                    beforePublication,
                    snapshot(),
                    "Failed publication left partial data.");

            assertEquals(0L, postCount(experienceId));

            // Publish normally for the deletion rollback test
            var validPreview =
                    experiencePostService.preparePreview(
                        accountA.appId(),
                        experienceId,
                        postForm(
                            "STABLE_PUBLIC_TITLE",
                            "STABLE_PUBLIC_QUESTION"));

            experiencePostService.publish(
                    accountA.appId(),
                    experienceId,
                    validPreview,
                    true);

            var beforeDeletion = snapshot();

            Long publishedPostId = ((Number)
                    storedPost(experienceId).get("id"))
                    .longValue();

            // Delete all related records, then force a failure
            assertThrows(
                DataIntegrityViolationException.class,
                () -> transaction.executeWithoutResult(
                    status -> {

                        experienceService.delete(
                            accountA.appId(),
                            experienceId);

                        assertEquals(
                            0L,
                            postCount(experienceId));

                        assertEquals(
                            List.of(List.of(), List.of()),
                            privateData(experienceId));

                        // Reference the deleted post to violate the FK
                        jdbc.update("""
                            INSERT INTO experience_post_questions
                                (post_id, question, sort_order)
                            VALUES (?, ?, 10)
                            """,
                            publishedPostId,
                            "INVALID_SHARED_PARENT");
                    }));

            assertEquals(
                    beforeDeletion,
                    snapshot(),
                    "Failed deletion did not restore all records.");

            assertEquals(
                    List.of("STABLE_PUBLIC_QUESTION"),
                    storedPostQuestions(experienceId));

            assertEquals(1L, postCount(experienceId));

        } finally {

            SecurityContextHolder.setContext(
                    previousContext);
        }
    }

    // Test 23: match companies and filter published experiences
    @Test
    void matchesAndFiltersCommunityPosts()
            throws Exception {

        HttpClient readerClient =
                login(EMAIL_A, PASSWORD_A);

        HttpClient authorClient =
                login(EMAIL_B, PASSWORD_B);

        AccountData reader = createCommunityReader(
                "COMMUNITY_MATCH_READER",
                "株式会社ＣＯＭＭＵＮＩＴＹ",
                "https://www.match.example.test/recruit");

        publishCommunityFixture(
                authorClient, accountB,
                "MATCH_BOTH",
                "株式会社community",
                "match.example.test",
                "2027", "INTERVIEW",
                "MATCH_BOTH_QUESTION");

        publishCommunityFixture(
                authorClient, accountB,
                "MATCH_NAME",
                "株式会社community",
                null,
                "2027", "INTERVIEW",
                "MATCH_NAME_QUESTION");

        publishCommunityFixture(
                authorClient, accountB,
                "MATCH_DOMAIN",
                "別の企業表記",
                "WWW.MATCH.EXAMPLE.TEST",
                "2026", "EXAM",
                "MATCH_DOMAIN_QUESTION");

        publishCommunityFixture(
                authorClient, accountB,
                "MATCH_CONFLICT",
                "株式会社community",
                "different.example.test",
                "2027", "BRIEFING",
                "MATCH_CONFLICT_QUESTION");

        publishCommunityFixture(
                authorClient, accountB,
                "UNRELATED_POST",
                "無関係株式会社",
                "unrelated.example.test",
                "2027", "INTERVIEW",
                "UNRELATED_QUESTION");

        publishCommunityFixture(
                authorClient, accountB,
                "ACCENT_MISMATCH",
                "株式会社communitý",
                "accent.example.test",
                "2027", "INTERVIEW",
                "ACCENT_MISMATCH_QUESTION");

        // An unpublished private experience must never appear
        createPrivateExperience(
                authorClient,
                accountB,
                "UNPUBLISHED_COMMUNITY");

        var before = snapshot();

        String html = readCommunity(
                readerClient, reader, "");

        assertTrue(html.contains("MATCH_BOTH-PUBLIC"));
        assertTrue(html.contains("MATCH_NAME-PUBLIC"));
        assertTrue(html.contains("MATCH_DOMAIN-PUBLIC"));
        assertTrue(html.contains("MATCH_CONFLICT-PUBLIC"));

        assertTrue(html.contains("企業名・ドメイン一致"));
        assertTrue(html.contains("企業名一致・ドメイン相違"));

        assertFalse(html.contains("UNRELATED_POST-PUBLIC"));
        assertFalse(html.contains("ACCENT_MISMATCH-PUBLIC"));
        assertFalse(html.contains("UNPUBLISHED_COMMUNITY"));

        assertFalse(html.contains("MATCH_BOTH-PRIVATE-ANSWER"));
        assertFalse(html.contains("MATCH_BOTH-PRIVATE-REFLECTION"));

        // Filter by recruitment year
        String yearFiltered = readCommunity(
                readerClient,
                reader,
                "&communityYear=2026");

        assertTrue(yearFiltered.contains("MATCH_DOMAIN-PUBLIC"));
        assertFalse(yearFiltered.contains("MATCH_BOTH-PUBLIC"));
        assertFalse(yearFiltered.contains("MATCH_NAME-PUBLIC"));

        // Filter by recruitment year and experience type
        String typeFiltered = readCommunity(
                readerClient,
                reader,
                "&communityYear=2027"
                    + "&communityType=INTERVIEW");

        assertTrue(typeFiltered.contains("MATCH_BOTH-PUBLIC"));
        assertTrue(typeFiltered.contains("MATCH_NAME-PUBLIC"));
        assertFalse(typeFiltered.contains("MATCH_DOMAIN-PUBLIC"));
        assertFalse(typeFiltered.contains("MATCH_CONFLICT-PUBLIC"));

        // Community reads must not change any database records
        assertEquals(before, snapshot());
    }

    // Test 24: protect private data and remove withdrawn posts
    @Test
    void protectsCommunityPrivacyAndWithdrawal()
            throws Exception {

        HttpClient readerClient =
                login(EMAIL_A, PASSWORD_A);

        HttpClient authorClient =
                login(EMAIL_B, PASSWORD_B);

        AccountData reader = createCommunityReader(
                "COMMUNITY_PRIVACY_READER",
                "共有検証株式会社",
                "https://privacy.example.test");

        Long experienceId =
                publishCommunityFixture(
                    authorClient,
                    accountB,
                    "COMMUNITY_PRIVACY",
                    "共有検証株式会社",
                    "privacy.example.test",
                    "2027",
                    "INTERVIEW",
                    "<script>COMMUNITY_XSS</script>");

        String html = readCommunity(
                readerClient, reader, "");

        assertTrue(html.contains(
                "COMMUNITY_PRIVACY-PUBLIC"));

        // Published user text must be escaped
        assertTrue(html.contains(
                "&lt;script&gt;COMMUNITY_XSS&lt;/script&gt;"));

        assertFalse(html.contains(
                "<script>COMMUNITY_XSS</script>"));

        // No private source data or author identity
        assertFalse(html.contains("COMMUNITY_PRIVACY-PRIVATE"));
        assertFalse(html.contains(EMAIL_B));
        assertFalse(html.contains("UNSELECTED_PRIVATE_QUESTION"));

        assertFalse(html.contains(
                storedPost(experienceId)
                    .get("public_id").toString()));

        assertFalse(html.contains(
                sharePath(accountB, experienceId)));

        // Community viewing does not grant access to the source
        assertStatus(
                404,
                get(
                    readerClient,
                    applicationPath(accountB)
                        + "?experienceView=community"));

        assertStatus(
                302,
                get(
                    newClient(),
                    applicationPath(reader)
                        + "?experienceView=community"));

        var privateBefore =
                privateData(experienceId);

        // The author withdraws the published snapshot
        assertExperienceRedirect(
                accountB,
                post(
                    authorClient,
                    sharePath(accountB, experienceId)
                        + "/withdraw",
                    Map.of(),
                    csrf(
                        authorClient,
                        applicationPath(accountB))));

        assertEquals(
                privateBefore,
                privateData(experienceId));

        assertFalse(readCommunity(
                readerClient, reader, "")
                .contains("COMMUNITY_PRIVACY-PUBLIC"));

        // Publish another snapshot and delete its private source
        Long deletedExperienceId =
                publishCommunityFixture(
                    authorClient,
                    accountB,
                    "COMMUNITY_DELETED",
                    "共有検証株式会社",
                    "privacy.example.test",
                    "2027",
                    "INTERVIEW",
                    "COMMUNITY_DELETED_QUESTION");

        assertTrue(readCommunity(
                readerClient, reader, "")
                .contains("COMMUNITY_DELETED-PUBLIC"));

        assertExperienceRedirect(
                accountB,
                post(
                    authorClient,
                    experiencePath(accountB)
                        + "/" + deletedExperienceId + "/delete",
                    Map.of(),
                    csrf(
                        authorClient,
                        applicationPath(accountB))));

        assertFalse(readCommunity(
                readerClient, reader, "")
                .contains("COMMUNITY_DELETED-PUBLIC"));

        assertEquals(
                0L,
                postCount(deletedExperienceId));
    }

    // Test 25: paginate published experiences in descending order
    @Test
    void paginatesCommunityPosts()
            throws Exception {

        HttpClient readerClient =
                login(EMAIL_A, PASSWORD_A);

        HttpClient authorClient =
                login(EMAIL_B, PASSWORD_B);

        AccountData reader = createCommunityReader(
                "COMMUNITY_PAGE_READER",
                "ページ検証株式会社",
                "https://pagination.example.test");

        for (int i = 0; i < 21; i++) {

            String marker = String.format(
                    Locale.ROOT,
                    "COMMUNITY_PAGE_%02d",
                    i);

            publishCommunityFixture(
                    authorClient,
                    accountB,
                    marker,
                    "ページ検証株式会社",
                    "pagination.example.test",
                    "2027",
                    "INTERVIEW",
                    marker + "_QUESTION");
        }

        String firstPage = readCommunity(
                readerClient,
                reader,
                "&communityPage=0");

        assertEquals(
                20L,
                Pattern.compile("\\bdata-community-post\\b")
                    .matcher(firstPage)
                    .results()
                    .count());

        assertTrue(firstPage.contains(
                "COMMUNITY_PAGE_20-PUBLIC"));

        assertFalse(firstPage.contains(
                "COMMUNITY_PAGE_00-PUBLIC"));

        assertTrue(firstPage.contains("次へ"));

        String secondPage = readCommunity(
                readerClient,
                reader,
                "&communityPage=1");

        assertEquals(
                1L,
                Pattern.compile("\\bdata-community-post\\b")
                    .matcher(secondPage)
                    .results()
                    .count());

        assertTrue(secondPage.contains(
                "COMMUNITY_PAGE_00-PUBLIC"));

        assertFalse(secondPage.contains(
                "COMMUNITY_PAGE_20-PUBLIC"));

        assertTrue(secondPage.contains("前へ"));
        assertFalse(secondPage.contains("次へ"));
    }

    // Test 26: manage a private note lifecycle
    @Test
    void managesPrivateNoteLifecycle()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long noteId = createPrivateNote(
                client,
                accountA,
                "NOTE_LIFECYCLE_TITLE",
                "第一行\n第二行");

        assertEquals(
                accountA.appId(),
                jdbc.queryForObject("""
                    SELECT application_id
                    FROM notes
                    WHERE id = ?
                    """,
                    Long.class,
                    noteId));

        assertEquals(
                "第一行\n第二行",
                jdbc.queryForObject("""
                    SELECT content
                    FROM notes
                    WHERE id = ?
                    """,
                    String.class,
                    noteId));

        HttpResponse<String> page =
                get(client, applicationPath(accountA));

        assertStatus(200, page);

        assertTrue(page.body().contains(
                "NOTE_LIFECYCLE_TITLE"));

        assertTrue(page.body().contains(
                "第一行"));

        assertTrue(page.body().contains(
                "第二行"));

        // Edit the note
        String path =
                notePath(accountA) + "/" + noteId;

        assertNoteRedirect(
                accountA,
                post(
                    client,
                    path,
                    Map.of(
                        "title", "NOTE_UPDATED_TITLE",
                        "content", "更新した内容\n  インデント"),
                    csrf(client, applicationPath(accountA))));

        assertStatus(
                200,
                get(client, applicationPath(accountA)));

        assertEquals(
                "NOTE_UPDATED_TITLE",
                jdbc.queryForObject("""
                    SELECT title
                    FROM notes
                    WHERE id = ?
                    """,
                    String.class,
                    noteId));

        assertEquals(
                "更新した内容\n  インデント",
                jdbc.queryForObject("""
                    SELECT content
                    FROM notes
                    WHERE id = ?
                    """,
                    String.class,
                    noteId));

        // Delete the private note
        assertNoteRedirect(
                accountA,
                post(
                    client,
                    path + "/delete",
                    Map.of(),
                    csrf(client, applicationPath(accountA))));

        assertEquals(
                0L,
                jdbc.queryForObject("""
                    SELECT COUNT(*)
                    FROM notes
                    WHERE id = ?
                    """,
                    Long.class,
                    noteId));

        page = get(
                client,
                applicationPath(accountA));

        assertStatus(200, page);

        assertFalse(page.body().contains(
                "NOTE_UPDATED_TITLE"));
    }

    // Test 27: isolate notes between users and applications
    @Test
    void isolatesPrivateNotes()
            throws Exception {

        HttpClient clientA =
                login(EMAIL_A, PASSWORD_A);

        HttpClient clientB =
                login(EMAIL_B, PASSWORD_B);

        Long noteA = createPrivateNote(
                clientA,
                accountA,
                "PRIVATE_NOTE_OWNER_A",
                "PRIVATE_NOTE_CONTENT_A");

        Long noteB = createPrivateNote(
                clientB,
                accountB,
                "PRIVATE_NOTE_OWNER_B",
                "PRIVATE_NOTE_CONTENT_B");

        assertPageIsolation(
                clientA,
                applicationPath(accountA),
                "PRIVATE_NOTE_CONTENT_A",
                "PRIVATE_NOTE_CONTENT_B");

        assertPageIsolation(
                clientB,
                applicationPath(accountB),
                "PRIVATE_NOTE_CONTENT_B",
                "PRIVATE_NOTE_CONTENT_A");

        // Another application owned by A
        AccountData anotherA =
                createFixture(
                    accountA.userId(),
                    "NOTE_OTHER_APPLICATION");

        Long anotherNote = createPrivateNote(
                clientA,
                anotherA,
                "PRIVATE_NOTE_OTHER",
                "PRIVATE_NOTE_OTHER_CONTENT");

        var before = snapshot();

        String csrfA =
                csrf(clientA, applicationPath(accountA));

        String csrfB =
                csrf(clientB, applicationPath(accountB));

        Map<String, String> fields = Map.of(
                "title", "FORBIDDEN_NOTE",
                "content", "FORBIDDEN_NOTE_CONTENT");

        // Reject another user's application
        assertStatus(
                404,
                get(clientA, applicationPath(accountB)));

        assertStatus(
                404,
                post(
                    clientA,
                    notePath(accountB),
                    fields,
                    csrfA));

        assertStatus(
                404,
                post(
                    clientA,
                    notePath(accountB) + "/" + noteB,
                    fields,
                    csrfA));

        assertStatus(
                404,
                post(
                    clientB,
                    notePath(accountA) + "/" + noteA + "/delete",
                    Map.of(),
                    csrfB));

        // Reject foreign note IDs under an owned application
        assertStatus(
                404,
                post(
                    clientA,
                    notePath(accountA) + "/" + noteB,
                    fields,
                    csrfA));

        assertStatus(
                404,
                post(
                    clientA,
                    notePath(accountA) + "/" + noteB + "/delete",
                    Map.of(),
                    csrfA));

        // Reject a note from another application of the same user
        assertStatus(
                404,
                post(
                    clientA,
                    notePath(accountA) + "/" + anotherNote,
                    fields,
                    csrfA));

        assertStatus(
                404,
                post(
                    clientA,
                    notePath(accountA) + "/" + anotherNote + "/delete",
                    Map.of(),
                    csrfA));

        // Invalid form input must not bypass ownership checks
        assertStatus(
                404,
                post(
                    clientA,
                    notePath(accountB) + "/" + noteB,
                    Map.of("title", ""),
                    csrfA));

        assertEquals(
                before,
                snapshot(),
                "Unauthorized requests changed private notes.");
    }

    // Test 28: validate note forms and escape user text
    @Test
    void validatesPrivateNoteForms()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        String path =
                notePath(accountA);

        String token =
                csrf(client, applicationPath(accountA));

        var before = snapshot();

        List<Map<String, String>> invalidForms =
                List.of(
                    Map.of(
                        "title", "   ",
                        "content", "RESTORE_NOTE_INPUT"),
                    Map.of(
                        "title", "x".repeat(201)),
                    Map.of(
                        "title", "NOTE_INVALID_LENGTH",
                        "content", "x".repeat(10001)));

        for (Map<String, String> fields : invalidForms) {

            assertNoteRedirect(
                    accountA,
                    post(client, path, fields, token));

            assertEquals(before, snapshot());

            HttpResponse<String> page =
                    get(client, applicationPath(accountA));

            assertStatus(200, page);

            assertTrue(page.body().contains(
                    "id=\"noteErrors\""));

            if (fields.containsValue("RESTORE_NOTE_INPUT")) {

                assertTrue(page.body().contains(
                        "RESTORE_NOTE_INPUT"));

                assertTrue(page.body().contains(
                        "タイトルを入力してください。"));
            }
        }

        // Submit fields that are not part of NoteForm
        Map<String, String> injected =
                Map.of(
                    "title", "NOTE_BINDING_TEST",
                    "content",
                        "<script>NOTE_XSS_MARKER</script>",
                    "id", "999999",
                    "userId", accountB.userId().toString(),
                    "applicationId", accountB.appId().toString(),
                    "application.id", accountB.appId().toString());

        assertNoteRedirect(
                accountA,
                post(
                    client,
                    path,
                    injected,
                    token));

        Long noteId =
                jdbc.queryForObject("""
                    SELECT id
                    FROM notes
                    WHERE application_id = ?
                      AND title = ?
                    """,
                    Long.class,
                    accountA.appId(),
                    "NOTE_BINDING_TEST");

        assertNotEquals(999999L, noteId);

        assertEquals(
                0L,
                jdbc.queryForObject("""
                    SELECT COUNT(*)
                    FROM notes
                    WHERE application_id = ?
                      AND title = ?
                    """,
                    Long.class,
                    accountB.appId(),
                    "NOTE_BINDING_TEST"));

        HttpResponse<String> page =
                get(client, applicationPath(accountA));

        assertStatus(200, page);

        assertTrue(page.body().contains(
                "&lt;script&gt;NOTE_XSS_MARKER&lt;/script&gt;"));

        assertFalse(page.body().contains(
                "<script>NOTE_XSS_MARKER</script>"));

        // Empty content is allowed
        Long emptyNote = createPrivateNote(
                client,
                accountA,
                "NOTE_EMPTY_CONTENT",
                "");

        assertNull(
                jdbc.queryForObject("""
                    SELECT content
                    FROM notes
                    WHERE id = ?
                    """,
                    String.class,
                    emptyNote));
    }

    // Test 29: enforce CSRF protection on note writes
    @Test
    void protectsNoteWritesWithCsrf()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long noteId = createPrivateNote(
                client,
                accountA,
                "NOTE_CSRF_TITLE",
                "NOTE_CSRF_CONTENT");

        String createPath =
                notePath(accountA);

        String updatePath =
                createPath + "/" + noteId;

        String deletePath =
                updatePath + "/delete";

        Map<String, String> fields =
                Map.of(
                    "title", "CSRF_FORBIDDEN_NOTE",
                    "content", "CSRF_FORBIDDEN_CONTENT");

        var before = snapshot();

        Map<String, Map<String, String>> requests =
                Map.of(
                    createPath, fields,
                    updatePath, fields,
                    deletePath, Map.of());

        for (var entry : requests.entrySet()) {

            assertStatus(
                    403,
                    post(
                        client,
                        entry.getKey(),
                        entry.getValue(),
                        null));

            assertStatus(
                    403,
                    post(
                        client,
                        entry.getKey(),
                        entry.getValue(),
                        "invalid-csrf-token"));
        }

        assertEquals(before, snapshot());

        // The legitimate owner can still update the note
        assertNoteRedirect(
                accountA,
                post(
                    client,
                    updatePath,
                    Map.of(
                        "title", "NOTE_CSRF_UPDATED",
                        "content", "合法な更新"),
                    csrf(client, applicationPath(accountA))));

        assertEquals(
                "NOTE_CSRF_UPDATED",
                jdbc.queryForObject("""
                    SELECT title
                    FROM notes
                    WHERE id = ?
                    """,
                    String.class,
                    noteId));
    }

    // Test 30: upload, download and delete a real stored file
    @Test
    void managesPrivateAttachmentLifecycle()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        String filename = "ATTACHMENT_LIFECYCLE.txt";

        String content = "面接資料\nSynthetic file content";

        byte[] expected =
                content.getBytes(StandardCharsets.UTF_8);

        long usageBefore =
                attachmentUsage(accountA.userId());

        Long attachmentId = uploadTestAttachment(
                client,
                accountA,
                filename,
                content);

        Path stored = storedAttachmentPath(attachmentId);

        assertTrue(Files.isRegularFile(stored));

        assertArrayEquals(
                expected,
                Files.readAllBytes(stored));

        assertEquals(
                usageBefore + expected.length,
                attachmentUsage(accountA.userId()));

        assertEquals(
                accountA.appId(),
                jdbc.queryForObject("""
                    SELECT application_id
                    FROM attachments
                    WHERE id = ?
                    """,
                    Long.class,
                    attachmentId));

        HttpResponse<String> detail =
                get(client, applicationPath(accountA));

        assertStatus(200, detail);

        assertTrue(detail.body().contains(filename));

        // The actual object key must not appear in the page
        assertFalse(detail.body().contains(
                stored.getFileName().toString()));

        HttpResponse<byte[]> downloaded =
                downloadAttachment(
                    client,
                    accountA,
                    attachmentId);

        assertEquals(200, downloaded.statusCode());

        assertArrayEquals(expected, downloaded.body());

        assertTrue(downloaded.headers()
                .firstValue("Content-Disposition")
                .orElse("")
                .startsWith("attachment"));

        assertTrue(downloaded.headers()
                .firstValue("Content-Disposition")
                .orElse("")
                .contains(filename));

        assertEquals(
                "application/octet-stream",
                downloaded.headers()
                    .firstValue("Content-Type")
                    .orElse(""));

        assertTrue(downloaded.headers()
                .firstValue("Cache-Control")
                .orElse("")
                .contains("no-store"));

        assertEquals(
                "nosniff",
                downloaded.headers()
                    .firstValue("X-Content-Type-Options")
                    .orElse(""));

        deleteTestAttachment(
                client,
                accountA,
                attachmentId);

        assertFalse(Files.exists(stored));

        assertEquals(
                usageBefore,
                attachmentUsage(accountA.userId()));

        assertEquals(
                404,
                downloadAttachment(
                    client,
                    accountA,
                    attachmentId)
                    .statusCode());

        assertFalse(get(
                client,
                applicationPath(accountA))
                .body()
                .contains(filename));
    }

    // Test 31: isolate attachments between users and applications
    @Test
    void isolatesPrivateAttachments()
            throws Exception {

        HttpClient clientA =
                login(EMAIL_A, PASSWORD_A);

        HttpClient clientB =
                login(EMAIL_B, PASSWORD_B);

        Long fileA = uploadTestAttachment(
                clientA,
                accountA,
                "ATTACHMENT_OWNER_A.txt",
                "PRIVATE_FILE_A");

        Long fileB = uploadTestAttachment(
                clientB,
                accountB,
                "ATTACHMENT_OWNER_B.txt",
                "PRIVATE_FILE_B");

        Path storedA = storedAttachmentPath(fileA);

        Path storedB = storedAttachmentPath(fileB);

        AccountData anotherA = createFixture(
                accountA.userId(),
                "ATTACHMENT_OTHER_APPLICATION");

        var before = snapshot();

        long objectsBefore = storedObjectCount();

        String tokenA =
                csrf(clientA, applicationPath(accountA));

        String tokenB =
                csrf(clientB, applicationPath(accountB));

        assertStatus(
                404,
                uploadMultipart(
                    clientA,
                    accountB,
                    "FORBIDDEN_UPLOAD.txt",
                    "text/plain",
                    "Forbidden".getBytes(
                        StandardCharsets.UTF_8),
                    tokenA));

        // A cannot download B's file
        assertEquals(
                404,
                downloadAttachment(
                    clientA, accountB, fileB)
                    .statusCode());

        // A cannot combine its own application with B's file ID
        assertEquals(
                404,
                downloadAttachment(
                    clientA, accountA, fileB)
                    .statusCode());

        // A cannot mix IDs from two applications it owns
        assertEquals(
                404,
                downloadAttachment(
                    clientA, anotherA, fileA)
                    .statusCode());

        // Unauthenticated downloads are rejected
        assertEquals(
                302,
                downloadAttachment(
                    newClient(), accountA, fileA)
                    .statusCode());

        assertStatus(
                404,
                post(
                    clientA,
                    attachmentPath(accountA)
                        + "/" + fileB + "/delete",
                    Map.of(),
                    tokenA));

        assertStatus(
                404,
                post(
                    clientB,
                    attachmentPath(accountA)
                        + "/" + fileA + "/delete",
                    Map.of(),
                    tokenB));

        assertStatus(
                404,
                post(
                    clientA,
                    attachmentPath(anotherA)
                        + "/" + fileA + "/delete",
                    Map.of(),
                    tokenA));

        assertPageIsolation(
                clientA,
                applicationPath(accountA),
                "ATTACHMENT_OWNER_A.txt",
                "ATTACHMENT_OWNER_B.txt");

        assertPageIsolation(
                clientB,
                applicationPath(accountB),
                "ATTACHMENT_OWNER_B.txt",
                "ATTACHMENT_OWNER_A.txt");

        assertEquals(before, snapshot());

        assertEquals(
                objectsBefore,
                storedObjectCount());

        assertEquals(
                "PRIVATE_FILE_A",
                Files.readString(storedA));

        assertEquals(
                "PRIVATE_FILE_B",
                Files.readString(storedB));

        // Clean up through authorized operations
        deleteTestAttachment(clientA, accountA, fileA);

        deleteTestAttachment(clientB, accountB, fileB);
    }

    // Test 32: reject invalid uploads and missing CSRF tokens
    @Test
    void validatesUploadsAndProtectsAttachmentWrites()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long existing = uploadTestAttachment(
                client,
                accountA,
                "ATTACHMENT_CSRF.txt",
                "Protected file");

        var before = snapshot();

        long objectsBefore = storedObjectCount();

        String token =
                csrf(client, applicationPath(accountA));

        byte[] data =
                "Synthetic content".getBytes(
                    StandardCharsets.UTF_8);

        // The declared MIME type must not bypass validation
        assertStatus(
                400,
                uploadMultipart(
                    client,
                    accountA,
                    "fake.pdf",
                    "application/pdf",
                    data,
                    token));

        assertStatus(
                400,
                uploadMultipart(
                    client,
                    accountA,
                    "page.html",
                    "text/html",
                    data,
                    token));

        assertStatus(
                400,
                uploadMultipart(
                    client,
                    accountA,
                    "empty.txt",
                    "text/plain",
                    new byte[0],
                    token));

        // Multipart uploads must require a valid CSRF token
        assertStatus(
                403,
                uploadMultipart(
                    client,
                    accountA,
                    "NO_CSRF.txt",
                    "text/plain",
                    data,
                    null));

        assertStatus(
                403,
                uploadMultipart(
                    client,
                    accountA,
                    "INVALID_CSRF.txt",
                    "text/plain",
                    data,
                    "invalid-token"));

        String deletePath =
                attachmentPath(accountA)
                    + "/" + existing + "/delete";

        assertStatus(
                403,
                post(
                    client,
                    deletePath,
                    Map.of(),
                    null));

        assertStatus(
                403,
                post(
                    client,
                    deletePath,
                    Map.of(),
                    "invalid-token"));

        assertEquals(before, snapshot());

        assertEquals(
                objectsBefore,
                storedObjectCount());

        deleteTestAttachment(
                client,
                accountA,
                existing);
    }

    // Test 33: enforce account-wide quota under concurrent uploads
    @Test
    void enforcesConcurrentAttachmentQuota()
            throws Exception {

        HttpClient firstClient =
                login(EMAIL_A, PASSWORD_A);

        HttpClient secondClient =
                login(EMAIL_A, PASSWORD_A);

        AccountData anotherA = createFixture(
                accountA.userId(),
                "ATTACHMENT_QUOTA_APPLICATION");

        long maxBytes =
                AttachmentUploadValidator.MAX_USER_BYTES;

        long originalUsage =
                attachmentUsage(accountA.userId());

        long simulatedSize =
                maxBytes - originalUsage - 3;

        assertTrue(simulatedSize > 0);

        String seedKey =
                UUID.randomUUID().toString();

        // Synthetic metadata only: do not allocate a 500MB file
        jdbc.update("""
                INSERT INTO attachments (
                    application_id,
                    original_filename,
                    object_key,
                    content_type,
                    size_bytes
                )
                VALUES (?, ?, ?, ?, ?)
                """,
                anotherA.appId(),
                "QUOTA_TEST_SEED.txt",
                seedKey,
                "text/plain",
                simulatedSize);

        try {

            assertEquals(
                    maxBytes - 3,
                    attachmentUsage(accountA.userId()));

            long objectsBefore =
                    storedObjectCount();

            String firstToken =
                    csrf(
                        firstClient,
                        applicationPath(accountA));

            String secondToken =
                    csrf(
                        secondClient,
                        applicationPath(anotherA));

            byte[] content =
                    "abc".getBytes(StandardCharsets.UTF_8);

            HttpResponse<String> firstResponse;

            HttpResponse<String> secondResponse;

            // Two sessions of the same user upload concurrently
            try (var executor =
                    Executors.newFixedThreadPool(2)) {

                var first = executor.submit(() ->
                        uploadMultipart(
                            firstClient,
                            accountA,
                            "QUOTA_FIRST.txt",
                            "text/plain",
                            content,
                            firstToken));

                var second = executor.submit(() ->
                        uploadMultipart(
                            secondClient,
                            anotherA,
                            "QUOTA_SECOND.txt",
                            "text/plain",
                            content,
                            secondToken));

                firstResponse =
                        first.get(40, TimeUnit.SECONDS);

                secondResponse =
                        second.get(40, TimeUnit.SECONDS);
            }

            List<Integer> statuses = List.of(
                    firstResponse.statusCode(),
                    secondResponse.statusCode())
                    .stream()
                    .sorted()
                    .toList();

            // Exactly one upload may consume the remaining quota
            assertEquals(
                    List.of(201, 400),
                    statuses);

            assertEquals(
                    maxBytes,
                    attachmentUsage(accountA.userId()));

            assertEquals(
                    objectsBefore + 1,
                    storedObjectCount());

            HttpResponse<String> rejected =
                    firstResponse.statusCode() == 400
                        ? firstResponse
                        : secondResponse;

            assertTrue(rejected.body().contains("500MB"));

            // Identify and remove the successful upload
            boolean firstSucceeded =
                    firstResponse.statusCode() == 201;

            AccountData winningAccount =
                    firstSucceeded ? accountA : anotherA;

            HttpClient winningClient =
                    firstSucceeded ? firstClient : secondClient;

            String winningFilename =
                    firstSucceeded
                        ? "QUOTA_FIRST.txt"
                        : "QUOTA_SECOND.txt";

            Long uploadedId =
                    jdbc.queryForObject("""
                        SELECT id
                        FROM attachments
                        WHERE application_id = ?
                          AND original_filename = ?
                        """,
                        Long.class,
                        winningAccount.appId(),
                        winningFilename);

            deleteTestAttachment(
                    winningClient,
                    winningAccount,
                    uploadedId);

            assertEquals(
                    maxBytes - 3,
                    attachmentUsage(accountA.userId()));

        } finally {

            // Remove only the synthetic quota fixture
            jdbc.update("""
                    DELETE FROM attachments
                    WHERE object_key = ?
                    """,
                    seedKey);
        }

        assertEquals(
                originalUsage,
                attachmentUsage(accountA.userId()));
    }

    // Test 34: reconcile physical files after real DB rollbacks
    @Test
    void rollsBackAttachmentStorageChanges()
            throws Exception {

        AppUser account = userRepository
                .findByEmail(EMAIL_A)
                .orElseThrow();

        LoginUser principal = new LoginUser(account);

        var previousContext =
                SecurityContextHolder.getContext();

        var testContext =
                SecurityContextHolder.createEmptyContext();

        testContext.setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                    principal,
                    null,
                    principal.getAuthorities()));

        SecurityContextHolder.setContext(testContext);

        try {

            TransactionTemplate transaction =
                    new TransactionTemplate(
                        transactionManager);

            transaction.setIsolationLevel(
                    TransactionDefinition
                        .ISOLATION_READ_COMMITTED);

            byte[] content =
                    "Transaction test file".getBytes(
                        StandardCharsets.UTF_8);

            var beforeUpload = snapshot();

            long objectsBefore =
                    storedObjectCount();

            // Upload a real file and force database rollback
            Path rolledBackFile =
                    transaction.execute(status -> {

                        var uploaded =
                                attachmentService.upload(
                                    accountA.appId(),
                                    "ROLLBACK_UPLOAD.txt",
                                    new java.io.ByteArrayInputStream(
                                        content));

                        Path path =
                                storedAttachmentPath(
                                    uploaded.id());

                        assertTrue(Files.exists(path));

                        status.setRollbackOnly();

                        return path;
                    });

            assertNotNull(rolledBackFile);

            assertFalse(
                    Files.exists(rolledBackFile),
                    "Rolled-back upload left a stored object.");

            assertEquals(
                    beforeUpload,
                    snapshot());

            assertEquals(
                    objectsBefore,
                    storedObjectCount());

            // Upload another file and allow the transaction to commit
            var uploaded = attachmentService.upload(
                    accountA.appId(),
                    "ROLLBACK_DELETE.txt",
                    new java.io.ByteArrayInputStream(
                        content));

            Path stored =
                    storedAttachmentPath(uploaded.id());

            assertTrue(Files.isRegularFile(stored));

            var beforeDelete = snapshot();

            // Delete the metadata but force transaction rollback
            transaction.executeWithoutResult(status -> {

                attachmentService.delete(
                        accountA.appId(),
                        uploaded.id());

                // The physical object must remain until DB commit
                assertTrue(Files.exists(stored));

                status.setRollbackOnly();
            });

            assertEquals(
                    beforeDelete,
                    snapshot());

            assertTrue(
                    Files.exists(stored),
                    "Deletion rollback removed the stored object.");

            assertArrayEquals(
                    content,
                    Files.readAllBytes(stored));

            // A normal committed deletion removes the object
            attachmentService.delete(
                    accountA.appId(),
                    uploaded.id());

            assertFalse(Files.exists(stored));

            assertEquals(
                    beforeUpload,
                    snapshot());

            assertEquals(
                    objectsBefore,
                    storedObjectCount());

        } finally {

            SecurityContextHolder.setContext(
                    previousContext);
        }
    }

    // Test 35: manage note associations without duplicating files
    @Test
    void managesAttachmentNoteAssociations()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long firstNote = createPrivateNote(
                client,
                accountA,
                "LINK_NOTE_FIRST",
                "First note");

        Long secondNote = createPrivateNote(
                client,
                accountA,
                "LINK_NOTE_SECOND",
                "Second note");

        Long fileId = uploadTestAttachment(
                client,
                accountA,
                "LINK_EXISTING_FILE.txt",
                "Original file content");

        Path stored =
                storedAttachmentPath(fileId);

        long usageBefore =
                attachmentUsage(accountA.userId());

        long objectsBefore =
                storedObjectCount();

        assertNull(attachedNoteId(fileId));

        // Link an existing file
        changeAttachmentLink(
                client, accountA,
                fileId, firstNote, "link");

        assertEquals(
                firstNote,
                attachedNoteId(fileId));

        // Repeating the same operation is safe
        changeAttachmentLink(
                client, accountA,
                fileId, firstNote, "link");

        assertEquals(
                firstNote,
                attachedNoteId(fileId));

        // Do not silently move a linked file to another note
        changeAttachmentLink(
                client, accountA,
                fileId, secondNote, "link");

        assertEquals(
                firstNote,
                attachedNoteId(fileId));

        // Reject stale unlink requests
        changeAttachmentLink(
                client, accountA,
                fileId, secondNote, "unlink");

        assertEquals(
                firstNote,
                attachedNoteId(fileId));

        // Remove the association while retaining the file
        changeAttachmentLink(
                client, accountA,
                fileId, firstNote, "unlink");

        assertNull(attachedNoteId(fileId));

        assertEquals(
                usageBefore,
                attachmentUsage(accountA.userId()));

        assertEquals(
                objectsBefore,
                storedObjectCount());

        assertTrue(Files.isRegularFile(stored));

        // Link the existing file to the second note
        changeAttachmentLink(
                client, accountA,
                fileId, secondNote, "link");

        assertEquals(
                secondNote,
                attachedNoteId(fileId));

        // Deleting a note must preserve its attachments
        assertNoteRedirect(
                accountA,
                post(
                    client,
                    notePath(accountA)
                        + "/" + secondNote + "/delete",
                    Map.of(),
                    csrf(client, applicationPath(accountA))));

        assertStatus(
                200,
                get(client, applicationPath(accountA)));

        assertNull(attachedNoteId(fileId));

        assertTrue(Files.isRegularFile(stored));

        assertEquals(
                "Original file content",
                Files.readString(stored));

        assertEquals(
                usageBefore,
                attachmentUsage(accountA.userId()));

        assertEquals(
                objectsBefore,
                storedObjectCount());

        assertEquals(
                200,
                downloadAttachment(
                    client, accountA, fileId)
                    .statusCode());

        deleteTestAttachment(
                client, accountA, fileId);
    }

    // Test 36: upload a file directly into an owned note
    @Test
    void uploadsAttachmentWithNote()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long noteId = createPrivateNote(
                client,
                accountA,
                "LINKED_UPLOAD_NOTE",
                "Keep this note content");

        long usageBefore =
                attachmentUsage(accountA.userId());

        long objectsBefore =
                storedObjectCount();

        byte[] content =
                "Linked attachment content".getBytes(
                    StandardCharsets.UTF_8);

        assertStatus(
                201,
                uploadMultipart(
                    client,
                    accountA,
                    "LINKED_UPLOAD.txt",
                    "text/plain",
                    content,
                    csrf(client, applicationPath(accountA)),
                    noteId));

        Long attachmentId = jdbc.queryForObject("""
                SELECT id
                FROM attachments
                WHERE application_id = ?
                  AND original_filename = ?
                """,
                Long.class,
                accountA.appId(),
                "LINKED_UPLOAD.txt");

        assertEquals(
                noteId,
                attachedNoteId(attachmentId));

        Path stored =
                storedAttachmentPath(attachmentId);

        assertArrayEquals(
                content,
                Files.readAllBytes(stored));

        assertEquals(
                usageBefore + content.length,
                attachmentUsage(accountA.userId()));

        assertEquals(
                objectsBefore + 1,
                storedObjectCount());

        // Deleting the attachment must not delete the note
        deleteTestAttachment(
                client,
                accountA,
                attachmentId);

        assertFalse(Files.exists(stored));

        assertEquals(
                "Keep this note content",
                jdbc.queryForObject("""
                    SELECT content
                    FROM notes
                    WHERE id = ?
                    """,
                    String.class,
                    noteId));

        assertEquals(
                usageBefore,
                attachmentUsage(accountA.userId()));

        assertEquals(
                objectsBefore,
                storedObjectCount());
    }

    // Test 37: reject unauthorized attachment associations
    @Test
    void protectsAttachmentNoteAssociations()
            throws Exception {

        HttpClient clientA =
                login(EMAIL_A, PASSWORD_A);

        HttpClient clientB =
                login(EMAIL_B, PASSWORD_B);

        Long noteA = createPrivateNote(
                clientA, accountA,
                "LINK_OWNER_A", "Private note A");

        Long noteB = createPrivateNote(
                clientB, accountB,
                "LINK_OWNER_B", "Private note B");

        Long fileA = uploadTestAttachment(
                clientA, accountA,
                "LINK_OWNER_A.txt", "Private file A");

        Long fileB = uploadTestAttachment(
                clientB, accountB,
                "LINK_OWNER_B.txt", "Private file B");

        AccountData anotherA = createFixture(
                accountA.userId(),
                "LINK_OTHER_APPLICATION");

        Long otherNote = createPrivateNote(
                clientA, anotherA,
                "LINK_OTHER_NOTE", "Another application");

        changeAttachmentLink(
                clientA, accountA,
                fileA, noteA, "link");

        changeAttachmentLink(
                clientB, accountB,
                fileB, noteB, "link");

        var before = snapshot();

        long objectsBefore =
                storedObjectCount();

        String token =
                csrf(clientA, applicationPath(accountA));

        String pathA =
                attachmentPath(accountA) + "/" + fileA;

        String pathB =
                attachmentPath(accountB) + "/" + fileB;

        for (String action : List.of("link", "unlink")) {

            // Reject another user's application
            assertStatus(
                    404,
                    post(
                        clientA,
                        pathB + "/" + action,
                        Map.of("noteId", noteB.toString()),
                        token));

            // Reject a foreign attachment ID
            assertStatus(
                    404,
                    post(
                        clientA,
                        attachmentPath(accountA)
                            + "/" + fileB
                            + "/" + action,
                        Map.of("noteId", noteA.toString()),
                        token));

            // Reject a foreign note ID
            assertStatus(
                    404,
                    post(
                        clientA,
                        pathA + "/" + action,
                        Map.of("noteId", noteB.toString()),
                        token));

            // Reject another application of the same user
            assertStatus(
                    404,
                    post(
                        clientA,
                        pathA + "/" + action,
                        Map.of("noteId", otherNote.toString()),
                        token));

            // Reject missing and invalid CSRF tokens
            assertStatus(
                    403,
                    post(
                        clientA,
                        pathA + "/" + action,
                        Map.of("noteId", noteA.toString()),
                        null));

            assertStatus(
                    403,
                    post(
                        clientA,
                        pathA + "/" + action,
                        Map.of("noteId", noteA.toString()),
                        "invalid-token"));
        }

        // Reject uploads targeting foreign or missing notes
        for (Long invalidNote : List.of(
                noteB, otherNote, Long.MAX_VALUE)) {

            assertStatus(
                    404,
                    uploadMultipart(
                        clientA,
                        accountA,
                        "FORBIDDEN_LINK_UPLOAD.txt",
                        "text/plain",
                        "Forbidden".getBytes(
                            StandardCharsets.UTF_8),
                        token,
                        invalidNote));
        }

        // Reject linked multipart uploads without CSRF
        assertStatus(
                403,
                uploadMultipart(
                    clientA,
                    accountA,
                    "LINK_UPLOAD_NO_CSRF.txt",
                    "text/plain",
                    "Forbidden".getBytes(
                        StandardCharsets.UTF_8),
                    null,
                    noteA));

        assertEquals(before, snapshot());

        assertEquals(
                objectsBefore,
                storedObjectCount());

        assertEquals(
                noteA,
                attachedNoteId(fileA));

        assertEquals(
                noteB,
                attachedNoteId(fileB));

        deleteTestAttachment(
                clientA, accountA, fileA);

        deleteTestAttachment(
                clientB, accountB, fileB);
    }

    // Test 38: display note attachments and protect image previews
    @Test
    void displaysAndProtectsNoteImagePreviews()
            throws Exception {

        HttpClient clientA =
                login(EMAIL_A, PASSWORD_A);

        HttpClient clientB =
                login(EMAIL_B, PASSWORD_B);

        Long noteA = createPrivateNote(
                clientA,
                accountA,
                "PREVIEW_NOTE_A",
                "Private image note");

        Long otherNote = createPrivateNote(
                clientA,
                accountA,
                "PREVIEW_NOTE_OTHER",
                "Unrelated note");

        byte[] original =
                createTestPng();

        String filename =
                "PREVIEW_PRIVATE_IMAGE.png";

        assertStatus(
                201,
                uploadMultipart(
                    clientA,
                    accountA,
                    filename,
                    "image/png",
                    original,
                    csrf(clientA, applicationPath(accountA)),
                    noteA));

        Long fileId = jdbc.queryForObject("""
                SELECT id
                FROM attachments
                WHERE application_id = ?
                  AND original_filename = ?
                """,
                Long.class,
                accountA.appId(),
                filename);

        Path stored =
                storedAttachmentPath(fileId);

        assertEquals(
                noteA,
                attachedNoteId(fileId));

        HttpResponse<String> detail =
                get(clientA, applicationPath(accountA));

        assertStatus(200, detail);

        String targetCard =
                extractNoteCard(
                    detail.body(),
                    noteA);

        String unrelatedCard =
                extractNoteCard(
                    detail.body(),
                    otherNote);

        // The file appears only in its associated note card
        assertTrue(targetCard.contains(filename));

        assertFalse(unrelatedCard.contains(filename));

        assertTrue(
                targetCard.contains(
                    attachmentPath(accountA)
                        + "/" + fileId
                        + "/preview"));

        assertFalse(detail.body().contains(
                stored.getFileName().toString()));

        var before = snapshot();

        long objectsBefore =
                storedObjectCount();

        HttpResponse<byte[]> preview =
                previewAttachment(
                    clientA,
                    accountA,
                    fileId);

        assertEquals(
                200,
                preview.statusCode());

        assertEquals(
                "image/png",
                preview.headers()
                    .firstValue("Content-Type")
                    .orElse(""));

        assertTrue(
                preview.headers()
                    .firstValue("Cache-Control")
                    .orElse("")
                    .contains("no-store"));

        assertEquals(
                "nosniff",
                preview.headers()
                    .firstValue("X-Content-Type-Options")
                    .orElse(""));

        assertTrue(
                preview.headers()
                    .firstValue("Content-Disposition")
                    .orElse("")
                    .startsWith("inline"));

        BufferedImage decoded =
                ImageIO.read(
                    new ByteArrayInputStream(
                        preview.body()));

        assertNotNull(decoded);

        assertEquals(320, decoded.getWidth());
        assertEquals(180, decoded.getHeight());

        decoded.flush();

        // Another user cannot preview this image
        assertEquals(
                404,
                previewAttachment(
                    clientB, accountA, fileId)
                    .statusCode());

        assertEquals(
                404,
                previewAttachment(
                    clientB, accountB, fileId)
                    .statusCode());

        // An unauthenticated request cannot preview it
        assertEquals(
                302,
                previewAttachment(
                    newClient(), accountA, fileId)
                    .statusCode());

        // Previewing must not modify the original data
        assertEquals(before, snapshot());

        assertEquals(
                objectsBefore,
                storedObjectCount());

        assertArrayEquals(
                original,
                Files.readAllBytes(stored));

        assertArrayEquals(
                original,
                downloadAttachment(
                    clientA,
                    accountA,
                    fileId)
                    .body());

        // Unlink the image without deleting it
        changeAttachmentLink(
                clientA,
                accountA,
                fileId,
                noteA,
                "unlink");

        assertNull(attachedNoteId(fileId));

        detail = get(
                clientA,
                applicationPath(accountA));

        assertStatus(200, detail);

        assertFalse(
                extractNoteCard(
                    detail.body(), noteA)
                    .contains(filename));

        // The image is still available from the files tab
        assertEquals(
                200,
                previewAttachment(
                    clientA, accountA, fileId)
                    .statusCode());

        deleteTestAttachment(
                clientA, accountA, fileId);

        assertEquals(
                404,
                previewAttachment(
                    clientA, accountA, fileId)
                    .statusCode());
    }

    // Test 39: reject unsupported and malformed image previews
    @Test
    void rejectsInvalidAttachmentPreviews()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        Long textId =
                uploadTestAttachment(
                    client,
                    accountA,
                    "PREVIEW_TEXT.txt",
                    "Normal text attachment");

        // A file may pass signature validation but fail image decoding
        byte[] incompletePng = {
            (byte) 0x89,
            0x50, 0x4E, 0x47,
            0x0D, 0x0A, 0x1A, 0x0A
        };

        assertStatus(
                201,
                uploadMultipart(
                    client,
                    accountA,
                    "PREVIEW_BROKEN.png",
                    "image/png",
                    incompletePng,
                    csrf(client, applicationPath(accountA))));

        Long brokenId = jdbc.queryForObject("""
                SELECT id
                FROM attachments
                WHERE application_id = ?
                  AND original_filename = ?
                """,
                Long.class,
                accountA.appId(),
                "PREVIEW_BROKEN.png");

        var before =
                snapshot();

        long objectsBefore =
                storedObjectCount();

        assertEquals(
                422,
                previewAttachment(
                    client,
                    accountA,
                    textId)
                    .statusCode());

        assertEquals(
                422,
                previewAttachment(
                    client,
                    accountA,
                    brokenId)
                    .statusCode());

        assertEquals(
                before,
                snapshot());

        assertEquals(
                objectsBefore,
                storedObjectCount());

        // Rejected previews must not remove the original files
        assertEquals(
                200,
                downloadAttachment(
                    client,
                    accountA,
                    textId)
                    .statusCode());

        assertEquals(
                200,
                downloadAttachment(
                    client,
                    accountA,
                    brokenId)
                    .statusCode());

        deleteTestAttachment(
                client, accountA, textId);

        deleteTestAttachment(
                client, accountA, brokenId);
    }

    // Reject foreign experience IDs and application IDs
    private void rejectForeignExperienceWrites(
            HttpClient client,
            AccountData own,
            AccountData foreign,
            Long foreignExperienceId)
            throws Exception {

        String token =
                csrf(client, applicationPath(own));

        Map<String, String> fields = Map.of(
                "title", "FORBIDDEN_EXPERIENCE",
                "experienceType", "INTERVIEW",
                "questions[0].question",
                "FORBIDDEN_QUESTION");

        String foreignPath =
                experiencePath(foreign)
                + "/" + foreignExperienceId;

        // Try creating a record inside a foreign application
        assertStatus(
                404,
                post(
                    client,
                    experiencePath(foreign),
                    fields,
                    token));

        // Try editing a record in a foreign application
        assertStatus(
                404,
                post(
                    client,
                    foreignPath,
                    fields,
                    token));

        // Try deleting a record in a foreign application
        assertStatus(
                404,
                post(
                    client,
                    foreignPath + "/delete",
                    Map.of(),
                    token));

        // Combine an owned application with a foreign experience ID
        String mixedPath =
                experiencePath(own)
                + "/" + foreignExperienceId;

        assertStatus(
                404,
                post(
                    client,
                    mixedPath,
                    fields,
                    token));

        assertStatus(
                404,
                post(
                    client,
                    mixedPath + "/delete",
                    Map.of(),
                    token));
    }

    // Build an application detail path
    private String applicationPath(AccountData account) {

        return "/applications/" + account.appId();
    }

    // Build an experience collection path
    private String experiencePath(AccountData account) {

        return applicationPath(account) + "/experiences";
    }

    // Verify redirects back to the experience tab
    private void assertExperienceRedirect(
            AccountData account,
            HttpResponse<String> response) {

        assertStatus(302, response);

        assertTrue(
                response.headers()
                        .firstValue("Location")
                        .orElse("")
                        .endsWith(
                            applicationPath(account)
                            + "#experience"));
    }

    // Create a private experience through the real HTTP endpoint
    private Long createPrivateExperience(
            HttpClient client,
            AccountData account,
            String marker) throws Exception {

        String token =
                csrf(client, applicationPath(account));

        HttpResponse<String> response = post(
                client,
                experiencePath(account),
                Map.of(
                    "selectionStageId",
                    account.stageId().toString(),

                    "title", marker + "-TITLE",
                    "experienceType", "INTERVIEW",
                    "experiencedAt", eventDate.toString(),
                    "format", "ONLINE",
                    "durationMinutes", "30",

                    "content", marker + "-CONTENT",
                    "reflection", marker + "-REFLECTION",

                    "questions[0].question",
                    marker + "-QUESTION",

                    "questions[0].answer",
                    marker + "-ANSWER"),
                token);

        assertExperienceRedirect(account, response);

        return jdbc.queryForObject("""
                SELECT id
                FROM experiences
                WHERE application_id = ?
                  AND title = ?
                """,
                Long.class,
                account.appId(),
                marker + "-TITLE");
    }

    // Read stored questions in their display order
    private List<String> storedQuestions(
            Long experienceId) {

        return jdbc.queryForList("""
                SELECT question
                FROM experience_questions
                WHERE experience_id = ?
                ORDER BY sort_order, id
                """,
                String.class,
                experienceId);
    }

    // Create an experience form for transaction tests
    private ExperienceForm experienceForm(
            String title,
            String questionText) {

        ExperienceForm form =
                new ExperienceForm();

        form.setTitle(title);
        form.setExperienceType("INTERVIEW");

        ExperienceQuestionForm question =
                new ExperienceQuestionForm();

        question.setQuestion(questionText);
        question.setAnswer("Synthetic answer");

        form.setQuestions(List.of(question));

        return form;
    }

    // Build the sharing endpoint path
    private String sharePath(
            AccountData account,
            Long experienceId) {

        return experiencePath(account)
                + "/" + experienceId
                + "/share";
    }

    // Construct a synthetic sharing form
    private Map<String, String> shareFields(
            String title,
            String question) {

        return Map.ofEntries(
                Map.entry("companyName", "株式会社ＡＢＣ"),
                Map.entry("companyDomain", "WWW.EXAMPLE.CO.JP"),
                Map.entry("positionName", "SE"),
                Map.entry("recruitmentYear", "2027"),
                Map.entry("title", title),
                Map.entry("experienceType", "INTERVIEW"),
                Map.entry("experiencedMonth", "2026-12"),
                Map.entry("format", "ONLINE"),
                Map.entry("durationMinutes", "30"),
                Map.entry("questions[0].selected", "true"),
                Map.entry("questions[0].question", question),
                Map.entry("questions[1].selected", "false"),
                Map.entry("questions[1].question",
                        "UNSELECTED_PRIVATE_QUESTION"));
    }

    // Extract only the server-rendered preview dialog
    private String extractSharePreview(String html) {

        int start = html.indexOf(
                "id=\"experienceSharePreview\"");

        assertTrue(start >= 0,
                "Sharing preview dialog was not rendered.");

        int end = html.indexOf("</dialog>", start);

        assertTrue(end > start,
                "Sharing preview dialog was incomplete.");

        return html.substring(start, end);
    }

    // Store the preview token and its rendered content
    private record SharePreviewPage(
            String token,
            String html) {
    }

    // Generate a preview through the real HTTP endpoint
    private SharePreviewPage prepareSharePreview(
            HttpClient client,
            AccountData account,
            Long experienceId,
            Map<String, String> fields)
            throws Exception {

        String csrfToken =
                csrf(client, applicationPath(account));

        assertExperienceRedirect(
                account,
                post(
                    client,
                    sharePath(account, experienceId)
                        + "/preview",
                    fields,
                    csrfToken));

        HttpResponse<String> response =
                get(client, applicationPath(account));

        assertStatus(200, response);

        String preview =
                extractSharePreview(response.body());

        var matcher = Pattern.compile(
                "<input\\b[^>]*\\bname=\"token\"[^>]*>",
                Pattern.CASE_INSENSITIVE)
                .matcher(preview);

        assertTrue(matcher.find(),
                "Preview token was not rendered.");

        var valueMatcher =
                INPUT_VALUE.matcher(matcher.group());

        assertTrue(valueMatcher.find());

        String token = valueMatcher.group(1);

        assertTrue(token.matches(
                "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-"
                + "[0-9a-f]{4}-[0-9a-f]{12}"));

        return new SharePreviewPage(token, preview);
    }

    // Confirm a preview through the real publication endpoint
    private void publishShare(
            HttpClient client,
            AccountData account,
            Long experienceId,
            SharePreviewPage preview)
            throws Exception {

        String csrfToken =
                csrf(client, applicationPath(account));

        assertExperienceRedirect(
                account,
                post(
                    client,
                    sharePath(account, experienceId)
                        + "/publish",
                    Map.of(
                        "token", preview.token(),
                        "confirmed", "true"),
                    csrfToken));
    }

    // Read a published snapshot from the test database
    private Map<String, Object> storedPost(
            Long experienceId) {

        return jdbc.queryForMap("""
                SELECT *
                FROM experience_posts
                WHERE experience_id = ?
                """,
                experienceId);
    }

    private long postCount(Long experienceId) {

        return jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM experience_posts
                WHERE experience_id = ?
                """,
                Long.class,
                experienceId);
    }

    private List<String> storedPostQuestions(
            Long experienceId) {

        return jdbc.queryForList("""
                SELECT q.question
                FROM experience_post_questions q
                JOIN experience_posts p
                    ON p.id = q.post_id
                WHERE p.experience_id = ?
                ORDER BY q.sort_order, q.id
                """,
                String.class,
                experienceId);
    }

    // Capture only private data for a particular experience
    private List<List<Map<String, Object>>> privateData(
            Long experienceId) {

        return List.of(
                jdbc.queryForList("""
                    SELECT *
                    FROM experiences
                    WHERE id = ?
                    """,
                    experienceId),

                jdbc.queryForList("""
                    SELECT *
                    FROM experience_questions
                    WHERE experience_id = ?
                    ORDER BY id
                    """,
                    experienceId));
    }

    // Create a sharing form for direct transaction tests
    private ExperiencePostForm postForm(
            String title,
            String question) {

        ExperiencePostForm form =
                new ExperiencePostForm();

        form.setCompanyName("株式会社サンプル");
        form.setCompanyDomain("example.co.jp");
        form.setTitle(title);
        form.setExperienceType("INTERVIEW");

        ExperiencePostQuestionForm item =
                new ExperiencePostQuestionForm();

        item.setSelected(true);
        item.setQuestion(question);

        form.setQuestions(List.of(item));

        return form;
    }

    // Create an owned application for community browsing
    private AccountData createCommunityReader(
            String marker,
            String companyName,
            String websiteUrl) {

        AccountData reader =
                createFixture(accountA.userId(), marker);

        jdbc.update("""
                UPDATE companies
                SET name = ?, website_url = ?
                WHERE id = ? AND user_id = ?
                """,
                companyName,
                websiteUrl,
                reader.companyId(),
                reader.userId());

        return reader;
    }

    // Create and publish an independent community fixture
    private Long publishCommunityFixture(
            HttpClient client,
            AccountData author,
            String marker,
            String companyName,
            String domain,
            String year,
            String type,
            String question) throws Exception {

        Long experienceId =
                createPrivateExperience(
                    client,
                    author,
                    marker + "-PRIVATE");

        Map<String, String> fields =
                new LinkedHashMap<>(
                    shareFields(
                        marker + "-PUBLIC",
                        question));

        fields.put("companyName", companyName);
        fields.put("recruitmentYear", year);
        fields.put("experienceType", type);

        if (domain == null) {

            fields.remove("companyDomain");

        } else {

            fields.put("companyDomain", domain);
        }

        SharePreviewPage preview =
                prepareSharePreview(
                    client,
                    author,
                    experienceId,
                    fields);

        publishShare(
                client,
                author,
                experienceId,
                preview);

        // Consume the publication flash attributes
        assertStatus(
                200,
                get(client, applicationPath(author)));

        assertEquals(1L, postCount(experienceId));

        return experienceId;
    }

    // Read only the community panel
    private String readCommunity(
            HttpClient client,
            AccountData reader,
            String filters) throws Exception {

        HttpResponse<String> response = get(
                client,
                applicationPath(reader)
                    + "?experienceView=community"
                    + filters);

        assertStatus(200, response);

        String html = response.body();

        int start = html.indexOf(
                "id=\"experience-community\"");

        assertTrue(start >= 0);

        int end = html.indexOf("</section>", start);

        assertTrue(end > start);

        return html.substring(start, end);
    }

    // Build the private note collection path
    private String notePath(AccountData account) {

        return applicationPath(account) + "/notes";
    }

    // Verify redirects back to the notes tab
    private void assertNoteRedirect(
            AccountData account,
            HttpResponse<String> response) {

        assertStatus(302, response);

        assertTrue(
                response.headers()
                        .firstValue("Location")
                        .orElse("")
                        .endsWith(
                            applicationPath(account)
                                + "#notes"));
    }

    // Create a private note through the real HTTP endpoint
    private Long createPrivateNote(
            HttpClient client,
            AccountData account,
            String title,
            String content) throws Exception {

        assertNoteRedirect(
                account,
                post(
                    client,
                    notePath(account),
                    Map.of(
                        "title", title,
                        "content", content),
                    csrf(
                        client,
                        applicationPath(account))));

        // Follow the redirect and consume its flash attributes
        assertStatus(
                200,
                get(client, applicationPath(account)));

        return jdbc.queryForObject("""
                SELECT id
                FROM notes
                WHERE application_id = ?
                  AND title = ?
                """,
                Long.class,
                account.appId(),
                title);
    }

    // Build an attachment collection path
    private String attachmentPath(AccountData account) {

        return applicationPath(account) + "/attachments";
    }

    // Send a real multipart upload with a CSRF header
    private HttpResponse<String> uploadMultipart(
            HttpClient client,
            AccountData account,
            String filename,
            String contentType,
            byte[] content,
            String csrfToken)
            throws Exception {

        return uploadMultipart(
                client,
                account,
                filename,
                contentType,
                content,
                csrfToken,
                null);
    }

    private HttpResponse<String> uploadMultipart(
            HttpClient client,
            AccountData account,
            String filename,
            String contentType,
            byte[] content,
            String csrfToken,
            Long noteId)
            throws Exception {

        String boundary =
                "JobManagerBoundary"
                + UUID.randomUUID()
                    .toString()
                    .replace("-", "");

        String notePart = noteId == null
                ? ""
                : "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; "
                    + "name=\"noteId\"\r\n\r\n"
                    + noteId + "\r\n";

        String prefix =
                notePart
                + "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; "
                + "name=\"file\"; "
                + "filename=\"" + filename + "\"\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "\r\n";

        String suffix =
                "\r\n--" + boundary + "--\r\n";

        HttpRequest.Builder builder =
                HttpRequest.newBuilder(
                    uri(attachmentPath(account)))
                    .timeout(Duration.ofSeconds(30))
                    .header(
                        "Content-Type",
                        "multipart/form-data; boundary="
                            + boundary);

        if (csrfToken != null) {

            builder.header(
                    "X-CSRF-TOKEN",
                    csrfToken);
        }

        HttpRequest request = builder.POST(
                HttpRequest.BodyPublishers.concat(
                    HttpRequest.BodyPublishers.ofString(
                        prefix,
                        StandardCharsets.UTF_8),
                    HttpRequest.BodyPublishers.ofByteArray(
                        content),
                    HttpRequest.BodyPublishers.ofString(
                        suffix,
                        StandardCharsets.UTF_8)))
                .build();

        return client.send(
                request,
                HttpResponse.BodyHandlers.ofString(
                    StandardCharsets.UTF_8));
    }

    // Upload a small synthetic UTF-8 file
    private Long uploadTestAttachment(
            HttpClient client,
            AccountData account,
            String filename,
            String content)
            throws Exception {

        HttpResponse<String> response =
                uploadMultipart(
                    client,
                    account,
                    filename,
                    "text/plain",
                    content.getBytes(
                        StandardCharsets.UTF_8),
                    csrf(
                        client,
                        applicationPath(account)));

        assertStatus(201, response);

        return jdbc.queryForObject("""
                SELECT id
                FROM attachments
                WHERE application_id = ?
                  AND original_filename = ?
                ORDER BY id DESC
                LIMIT 1
                """,
                Long.class,
                account.appId(),
                filename);
    }

    // Resolve an object path only from trusted test metadata
    private Path storedAttachmentPath(Long attachmentId) {

        String key = jdbc.queryForObject("""
                SELECT object_key
                FROM attachments
                WHERE id = ?
                """,
                String.class,
                attachmentId);

        assertNotNull(key);

        assertEquals(
                UUID.fromString(key).toString(),
                key);

        return TEST_STORAGE_ROOT.resolve(key);
    }

    // Count physical objects in the isolated test directory
    private long storedObjectCount()
            throws IOException {

        try (var files = Files.list(TEST_STORAGE_ROOT)) {

            return files.count();
        }
    }

    // Calculate the real account-wide metadata usage
    private long attachmentUsage(Long userId) {

        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(f.size_bytes), 0)
                FROM attachments f
                JOIN applications a
                    ON a.id = f.application_id
                WHERE a.user_id = ?
                """,
                Long.class,
                userId);
    }

    // Download binary content without text conversion
    private HttpResponse<byte[]> downloadAttachment(
            HttpClient client,
            AccountData account,
            Long attachmentId)
            throws Exception {

        HttpRequest request = HttpRequest
                .newBuilder(uri(
                    attachmentPath(account)
                        + "/" + attachmentId
                        + "/download"))
                .timeout(Duration.ofSeconds(20))
                .GET()
                .build();

        return client.send(
                request,
                HttpResponse.BodyHandlers.ofByteArray());
    }

    // Delete an attachment through its real HTTP endpoint
    private void deleteTestAttachment(
            HttpClient client,
            AccountData account,
            Long attachmentId)
            throws Exception {

        HttpResponse<String> response =
                post(
                    client,
                    attachmentPath(account)
                        + "/" + attachmentId
                        + "/delete",
                    Map.of(),
                    csrf(
                        client,
                        applicationPath(account)));

        assertStatus(302, response);

        assertTrue(
                response.headers()
                    .firstValue("Location")
                    .orElse("")
                    .endsWith(
                        applicationPath(account)
                            + "#files"));

        // Consume the success flash attribute
        assertStatus(
                200,
                get(client, applicationPath(account)));
    }

    // Read the current note association of an attachment
    private Long attachedNoteId(Long attachmentId) {

        return jdbc.queryForObject("""
                SELECT note_id
                FROM attachments
                WHERE id = ?
                """,
                Long.class,
                attachmentId);
    }

    // Change an attachment association through HTTP
    private void changeAttachmentLink(
            HttpClient client,
            AccountData account,
            Long attachmentId,
            Long noteId,
            String action)
            throws Exception {

        assertNoteRedirect(
                account,
                post(
                    client,
                    attachmentPath(account)
                        + "/" + attachmentId
                        + "/" + action,
                    Map.of("noteId", noteId.toString()),
                    csrf(client, applicationPath(account))));

        assertStatus(
                200,
                get(client, applicationPath(account)));
    }

    // Request an image preview through the real HTTP endpoint
    private HttpResponse<byte[]> previewAttachment(
            HttpClient client,
            AccountData account,
            Long attachmentId)
            throws Exception {

        HttpRequest request =
                HttpRequest.newBuilder(
                    uri(
                        attachmentPath(account)
                            + "/" + attachmentId
                            + "/preview"))
                    .timeout(Duration.ofSeconds(20))
                    .GET()
                    .build();

        return client.send(
                request,
                HttpResponse.BodyHandlers.ofByteArray());
    }


    // Generate a valid PNG without using personal image files
    private byte[] createTestPng()
            throws IOException {

        BufferedImage image =
                new BufferedImage(
                    320,
                    180,
                    BufferedImage.TYPE_INT_RGB);

        ByteArrayOutputStream output =
                new ByteArrayOutputStream();

        try {

            assertTrue(
                    ImageIO.write(
                        image, "png", output));

            return output.toByteArray();

        } finally {

            image.flush();
        }
    }


    // Extract one note card from the detail page
    private String extractNoteCard(
            String html,
            Long noteId) {

        int start = html.indexOf(
                "data-note-id=\"" + noteId + "\"");

        assertTrue(
                start >= 0,
                "Note card was not rendered.");

        int end = html.indexOf(
                "</article>", start);

        assertTrue(end > start);

        return html.substring(start, end);
    }

    // Test 40: enforce multipart limits at the HTTP boundary
    @Test
    void rejectsOversizedMultipartUploads()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        String token =
                csrf(
                    client,
                    applicationPath(accountA));

        var before = snapshot();

        long objectsBefore =
                storedObjectCount();

        // Exceed the configured file limit by exactly one byte
        byte[] oversized =
                new byte[
                    AttachmentUploadValidator.MAX_FILE_BYTES + 1];

        byte[] signature =
                "%PDF-1.7".getBytes(
                    StandardCharsets.US_ASCII);

        System.arraycopy(
                signature,
                0,
                oversized,
                0,
                signature.length);

        HttpResponse<String> response =
                uploadMultipart(
                    client,
                    accountA,
                    "OVERSIZED_UPLOAD.pdf",
                    "application/pdf",
                    oversized,
                    token);

        assertStatus(413, response);

        assertFalse(
                Pattern.compile("\"trace\"\\s*:")
                    .matcher(response.body())
                    .find(),
                "The error response exposed a stack trace.");

        // The rejected request must not create metadata or files
        assertEquals(before, snapshot());

        assertEquals(
                objectsBefore,
                storedObjectCount());
    }

    // Test 41: manage only the authenticated user's profile
    @Test
    void managesOwnUserSettings()
            throws Exception {

        HttpClient clientA =
                login(EMAIL_A, PASSWORD_A);

        HttpClient secondClientA =
                login(EMAIL_A, PASSWORD_A);

        HttpClient clientB =
                login(EMAIL_B, PASSWORD_B);

        AppUser originalA =
                userRepository.findByEmail(EMAIL_A)
                        .orElseThrow();

        AppUser originalB =
                userRepository.findByEmail(EMAIL_B)
                        .orElseThrow();

        // Verify account-specific storage information
        Long fileId = uploadTestAttachment(
                clientA,
                accountA,
                "SETTINGS_QUOTA_TEST.txt",
                "Storage quota test");

        try {

            HttpResponse<String> settings =
                    get(clientA, "/settings");

            assertStatus(200, settings);

            assertTrue(
                    settings.body().contains(EMAIL_A));

            assertFalse(
                    settings.body().contains(EMAIL_B));

            assertFalse(
                    settings.body().contains(
                        originalA.getPasswordHash()));

            long usedBytes =
                    attachmentUsage(accountA.userId());

            assertTrue(
                    settings.body().contains(
                        "data-used-bytes=\""
                        + usedBytes
                        + "\""));

            String newName =
                    "SETTINGS_DISPLAY_NAME_A";

            // Additional account fields must not be editable
            assertStatus(
                    302,
                    post(
                        clientA,
                        "/settings/profile",
                        Map.of(
                            "displayName", "  " + newName + "  ",
                            "userId", accountB.userId().toString(),
                            "id", accountB.userId().toString(),
                            "email", "forged@example.test",
                            "role", "ADMIN",
                            "passwordHash", "FORGED_HASH"),
                        csrf(clientA, "/settings")));

            AppUser updatedA =
                    userRepository.findByEmail(EMAIL_A)
                            .orElseThrow();

            assertEquals(
                    newName,
                    updatedA.getDisplayName());

            assertEquals(
                    originalA.getEmail(),
                    updatedA.getEmail());

            assertEquals(
                    originalA.getRole(),
                    updatedA.getRole());

            assertEquals(
                    originalA.getPasswordHash(),
                    updatedA.getPasswordHash());

            assertFalse(
                    userRepository.existsByEmail(
                        "forged@example.test"));

            AppUser unchangedB =
                    userRepository.findByEmail(EMAIL_B)
                            .orElseThrow();

            assertEquals(
                    originalB.getDisplayName(),
                    unchangedB.getDisplayName());

            assertEquals(
                    originalB.getPasswordHash(),
                    unchangedB.getPasswordHash());

            // Consume the success message and verify the new name
            settings = get(clientA, "/settings");

            assertStatus(200, settings);

            assertTrue(
                    settings.body().contains(
                        "表示名を更新しました。"));

            assertTrue(
                    settings.body().contains(newName));

            // The existing session in another browser must refresh
            assertPageIsolation(
                    secondClientA,
                    "/dashboard",
                    newName,
                    originalB.getDisplayName());

            assertPageIsolation(
                    clientB,
                    "/dashboard",
                    originalB.getDisplayName(),
                    newName);

            // Reject blank and oversized display names
            for (String invalidName : List.of(
                    "   ",
                    "x".repeat(101))) {

                assertStatus(
                        302,
                        post(
                            clientA,
                            "/settings/profile",
                            Map.of(
                                "displayName",
                                invalidName),
                            csrf(clientA, "/settings")));

                assertStatus(
                        200,
                        get(clientA, "/settings"));

                assertEquals(
                        newName,
                        userRepository
                            .findByEmail(EMAIL_A)
                            .orElseThrow()
                            .getDisplayName());
            }

            // Display names must be escaped in HTML
            String xssName =
                    "<script>SETTINGS_XSS</script>";

            assertStatus(
                    302,
                    post(
                        clientA,
                        "/settings/profile",
                        Map.of("displayName", xssName),
                        csrf(clientA, "/settings")));

            HttpResponse<String> escapedPage =
                    get(clientA, "/settings");

            assertStatus(200, escapedPage);

            assertTrue(
                    escapedPage.body().contains(
                        "&lt;script&gt;SETTINGS_XSS&lt;/script&gt;"));

            assertFalse(
                    escapedPage.body().contains(xssName));

            // Profile writes must require a valid CSRF token
            assertStatus(
                    403,
                    post(
                        clientA,
                        "/settings/profile",
                        Map.of("displayName", "FORBIDDEN"),
                        null));

            assertStatus(
                    403,
                    post(
                        clientA,
                        "/settings/profile",
                        Map.of("displayName", "FORBIDDEN"),
                        "invalid-token"));

            assertEquals(
                    xssName,
                    userRepository.findByEmail(EMAIL_A)
                        .orElseThrow()
                        .getDisplayName());

            // Anonymous users cannot access settings
            assertStatus(
                    302,
                    get(newClient(), "/settings"));

        } finally {

            // Restore shared fixture data for other integration tests
            assertStatus(
                    302,
                    post(
                        clientA,
                        "/settings/profile",
                        Map.of(
                            "displayName",
                            originalA.getDisplayName()),
                        csrf(clientA, "/settings")));

            assertStatus(
                    200,
                    get(clientA, "/settings"));

            deleteTestAttachment(
                    clientA,
                    accountA,
                    fileId);
        }
    }

    // Test 42: reject invalid password changes without exposing secrets
    @Test
    void rejectsInvalidPasswordChanges()
            throws Exception {

        HttpClient client =
                login(EMAIL_A, PASSWORD_A);

        String originalHash =
                userRepository.findByEmail(EMAIL_A)
                    .orElseThrow()
                    .getPasswordHash();

        String foreignHash =
                userRepository.findByEmail(EMAIL_B)
                    .orElseThrow()
                    .getPasswordHash();

        String candidate =
                "SyntheticNewPassword2026";

        List<Map<String, String>> invalidForms =
                List.of(

                    // Wrong current password
                    Map.of(
                        "currentPassword", "WrongPassword123",
                        "newPassword", candidate,
                        "confirmPassword", candidate),

                    // Confirmation mismatch
                    Map.of(
                        "currentPassword", PASSWORD_A,
                        "newPassword", candidate,
                        "confirmPassword", "MismatchPassword123"),

                    // New password is too short
                    Map.of(
                        "currentPassword", PASSWORD_A,
                        "newPassword", "short",
                        "confirmPassword", "short"),

                    // 25 Japanese characters occupy 75 UTF-8 bytes
                    Map.of(
                        "currentPassword", PASSWORD_A,
                        "newPassword", "あ".repeat(25),
                        "confirmPassword", "あ".repeat(25)),

                    // Reusing the current password
                    Map.of(
                        "currentPassword", PASSWORD_A,
                        "newPassword", PASSWORD_A,
                        "confirmPassword", PASSWORD_A)
                );

        for (Map<String, String> fields : invalidForms) {

            HttpResponse<String> response =
                    post(
                        client,
                        "/settings/password",
                        fields,
                        csrf(client, "/settings"));

            assertStatus(302, response);

            assertTrue(
                    response.headers()
                        .firstValue("Location")
                        .orElse("")
                        .endsWith("/settings"));

            HttpResponse<String> page =
                    get(client, "/settings");

            assertStatus(200, page);

            assertFalse(
                    page.body().contains(PASSWORD_A));

            assertFalse(
                    page.body().contains(candidate));

            assertFalse(
                    page.body().contains("WrongPassword123"));

            assertFalse(
                    page.body().contains("MismatchPassword123"));

            assertFalse(
                    page.body().contains("あ".repeat(25)));

            assertEquals(
                    originalHash,
                    userRepository.findByEmail(EMAIL_A)
                        .orElseThrow()
                        .getPasswordHash());
        }

        Map<String, String> validFields =
                Map.of(
                    "currentPassword", PASSWORD_A,
                    "newPassword", candidate,
                    "confirmPassword", candidate);

        // Even valid credentials must not bypass CSRF
        assertStatus(
                403,
                post(
                    client,
                    "/settings/password",
                    validFields,
                    null));

        assertStatus(
                403,
                post(
                    client,
                    "/settings/password",
                    validFields,
                    "invalid-token"));

        assertEquals(
                originalHash,
                userRepository.findByEmail(EMAIL_A)
                    .orElseThrow()
                    .getPasswordHash());

        assertEquals(
                foreignHash,
                userRepository.findByEmail(EMAIL_B)
                    .orElseThrow()
                    .getPasswordHash());

        // Failed changes must not invalidate the existing session
        assertStatus(
                200,
                get(client, "/dashboard"));
    }

    // Test 43: revoke outdated sessions after a password change
    @Test
    void changesPasswordAndInvalidatesOldSessions()
            throws Exception {

        String email =
                "password-change@example.test";

        String oldPassword =
                "SyntheticOldPassword123";

        String newPassword =
                "SyntheticUpdatedPassword456";

        AppUser temporaryAccount =
                userRepository.saveAndFlush(
                    new AppUser(
                        email,
                        passwordEncoder.encode(oldPassword),
                        "Password Change Test"));

        try {

            HttpClient first =
                    login(email, oldPassword);

            HttpClient second =
                    login(email, oldPassword);

            HttpClient third =
                    login(email, oldPassword);

            String thirdToken =
                    csrf(third, "/settings");

            String oldHash =
                    temporaryAccount.getPasswordHash();

            String foreignHash =
                    userRepository.findByEmail(EMAIL_B)
                        .orElseThrow()
                        .getPasswordHash();

            HttpResponse<String> changed =
                    post(
                        first,
                        "/settings/password",
                        Map.of(
                            "currentPassword", oldPassword,
                            "newPassword", newPassword,
                            "confirmPassword", newPassword,
                            "userId", accountB.userId().toString()),
                        csrf(first, "/settings"));

            assertStatus(302, changed);

            assertTrue(
                    changed.headers()
                        .firstValue("Location")
                        .orElse("")
                        .endsWith("/login?passwordChanged"));

            AppUser updated =
                    userRepository.findByEmail(email)
                            .orElseThrow();

            assertNotEquals(
                    oldHash,
                    updated.getPasswordHash());

            assertNotEquals(
                    newPassword,
                    updated.getPasswordHash());

            assertTrue(
                    passwordEncoder.matches(
                        newPassword,
                        updated.getPasswordHash()));

            assertFalse(
                    passwordEncoder.matches(
                        oldPassword,
                        updated.getPasswordHash()));

            assertEquals(
                    foreignHash,
                    userRepository.findByEmail(EMAIL_B)
                        .orElseThrow()
                        .getPasswordHash());

            // The session used for changing the password is invalid
            assertStatus(
                    302,
                    get(first, "/settings"));

            // An existing session in another browser is also invalid
            HttpResponse<String> expired =
                    get(second, "/settings");

            assertStatus(302, expired);

            assertTrue(
                    expired.headers()
                        .firstValue("Location")
                        .orElse("")
                        .endsWith("/login?sessionExpired"));

            // A stale session must not be able to change account data
            HttpResponse<String> staleWrite =
                    post(
                        third,
                        "/settings/profile",
                        Map.of(
                            "displayName",
                            "STALE_SESSION_WRITE"),
                        thirdToken);

            assertStatus(302, staleWrite);

            assertTrue(
                    staleWrite.headers()
                        .firstValue("Location")
                        .orElse("")
                        .endsWith("/login?sessionExpired"));

            assertEquals(
                    "Password Change Test",
                    userRepository.findByEmail(email)
                        .orElseThrow()
                        .getDisplayName());

            // The old password must no longer authenticate
            HttpClient oldLoginClient =
                    newClient();

            HttpResponse<String> oldLogin =
                    post(
                        oldLoginClient,
                        "/login",
                        Map.of(
                            "email", email,
                            "password", oldPassword),
                        csrf(oldLoginClient, "/login"));

            assertStatus(302, oldLogin);

            assertTrue(
                    oldLogin.headers()
                        .firstValue("Location")
                        .orElse("")
                        .endsWith("/login?error"));

            // The new password must authenticate successfully
            HttpClient newLoginClient =
                    login(email, newPassword);

            assertStatus(
                    200,
                    get(newLoginClient, "/settings"));

            assertPageIsolation(
                    newLoginClient,
                    "/settings",
                    email,
                    EMAIL_B);

        } finally {

            // The temporary account has no owned business data
            userRepository.deleteById(
                    temporaryAccount.getId());
        }
    }

    // Download an account export without converting binary data
    private HttpResponse<byte[]> downloadExport(
            HttpClient client,
            String path)
            throws Exception {

        HttpRequest request =
                HttpRequest.newBuilder(uri(path))
                    .timeout(Duration.ofSeconds(30))
                    .GET()
                    .build();

        return client.send(
                request,
                HttpResponse.BodyHandlers.ofByteArray());
    }


    // Read generated CSV entries from the downloaded ZIP
    private Map<String, String> readExportZip(byte[] content)
            throws IOException {

        Map<String, String> files =
                new LinkedHashMap<>();

        try (var zip =
                new ZipInputStream(
                    new ByteArrayInputStream(content),
                    StandardCharsets.UTF_8)) {

            java.util.zip.ZipEntry entry;

            while ((entry = zip.getNextEntry()) != null) {

                assertFalse(entry.isDirectory());

                assertFalse(
                        files.containsKey(entry.getName()),
                        "Duplicate export entry.");

                byte[] bytes = zip.readAllBytes();

                String csv = new String(
                        bytes,
                        StandardCharsets.UTF_8);

                assertTrue(
                        csv.startsWith("\uFEFF"),
                        "Missing UTF-8 BOM: "
                            + entry.getName());

                files.put(
                        entry.getName(),
                        csv);

                zip.closeEntry();
            }
        }

        return files;
    }


    private void assertExportHeaders(
            HttpResponse<byte[]> response,
            String contentType,
            String extension) {

        assertEquals(
                200,
                response.statusCode());

        assertTrue(
                response.headers()
                    .firstValue("Content-Type")
                    .orElse("")
                    .startsWith(contentType));

        String disposition =
                response.headers()
                    .firstValue("Content-Disposition")
                    .orElse("");

        assertTrue(
                disposition.startsWith("attachment"));

        assertTrue(
                disposition.contains(extension));

        assertTrue(
                response.headers()
                    .firstValue("Cache-Control")
                    .orElse("")
                    .contains("no-store"));

        assertEquals(
                "nosniff",
                response.headers()
                    .firstValue("X-Content-Type-Options")
                    .orElse(""));
    }

    // Test 44: export only matching owned applications
    @Test
    void exportsFilteredApplicationCsv()
            throws Exception {

        HttpClient clientA =
                login(EMAIL_A, PASSWORD_A);

        HttpClient clientB =
                login(EMAIL_B, PASSWORD_B);

        AccountData screening = createFixture(
                accountA.userId(),
                "EXPORT_LIST_A_SCREENING");

        AccountData offer = createFixture(
                accountA.userId(),
                "EXPORT_LIST_A_OFFER");

        createFixture(
                accountB.userId(),
                "EXPORT_LIST_B");

        jdbc.update("""
                UPDATE applications
                SET status = 'OFFER'
                WHERE id = ?
                """,
                offer.appId());

        var before = snapshot();

        // Verify the unfiltered export
        HttpResponse<byte[]> all =
                downloadExport(
                    clientA,
                    "/applications/export.csv");

        assertExportHeaders(
                all,
                "text/csv",
                ".csv");

        String csv = new String(
                all.body(),
                StandardCharsets.UTF_8);

        assertTrue(
                csv.startsWith(
                    "\uFEFF\"企業名\",\"業種\""));

        assertTrue(
                csv.contains(
                    "EXPORT_LIST_A_SCREENING-COMPANY"));

        assertTrue(
                csv.contains(
                    "EXPORT_LIST_A_OFFER-COMPANY"));

        assertFalse(
                csv.contains("EXPORT_LIST_B"));

        // Full-width text must use the same normalization as the page
        String keyword =
                "ＥＸＰＯＲＴ＿ＬＩＳＴ＿Ａ";

        String query =
                "?keyword=" + encode(keyword)
                + "&status=SCREENING";

        HttpResponse<String> page =
                get(clientA, "/applications" + query);

        assertStatus(200, page);

        HttpResponse<byte[]> filtered =
                downloadExport(
                    clientA,
                    "/applications/export.csv"
                        + query
                        + "&userId="
                        + accountB.userId());

        assertExportHeaders(
                filtered,
                "text/csv",
                ".csv");

        String filteredCsv = new String(
                filtered.body(),
                StandardCharsets.UTF_8);

        assertTrue(
                filteredCsv.contains(
                    "EXPORT_LIST_A_SCREENING-COMPANY"));

        assertTrue(
                filteredCsv.contains(
                    "\"選考中\""));

        assertTrue(
                filteredCsv.contains(
                    "EXPORT_LIST_A_SCREENING-STAGE"));

        assertTrue(
                filteredCsv.contains(
                    "EXPORT_LIST_A_SCREENING-SCHEDULE"));

        assertFalse(
                filteredCsv.contains(
                    "EXPORT_LIST_A_OFFER-COMPANY"));

        assertFalse(
                filteredCsv.contains(
                    "EXPORT_LIST_B"));

        // The fixture has one matching application plus the header
        assertEquals(
                2L,
                filteredCsv.lines().count());

        // An unmatched search returns a header-only CSV
        HttpResponse<byte[]> empty =
                downloadExport(
                    clientA,
                    "/applications/export.csv"
                        + "?keyword=NO_MATCH_EXPORT_44");

        assertExportHeaders(
                empty,
                "text/csv",
                ".csv");

        String emptyCsv = new String(
                empty.body(),
                StandardCharsets.UTF_8);

        assertEquals(
                1L,
                emptyCsv.lines().count());

        // User B must receive only B's records
        HttpResponse<byte[]> foreign =
                downloadExport(
                    clientB,
                    "/applications/export.csv");

        assertExportHeaders(
                foreign,
                "text/csv",
                ".csv");

        String foreignCsv = new String(
                foreign.body(),
                StandardCharsets.UTF_8);

        assertTrue(
                foreignCsv.contains(
                    "EXPORT_LIST_B-COMPANY"));

        assertFalse(
                foreignCsv.contains(
                    "EXPORT_LIST_A_SCREENING"));

        assertEquals(before, snapshot());
    }

    // Test 45: export all private business records without leaking secrets
    @Test
    void exportsPrivateAccountZip()
            throws Exception {

        HttpClient clientA =
                login(EMAIL_A, PASSWORD_A);

        HttpClient clientB =
                login(EMAIL_B, PASSWORD_B);

        AccountData dataA = createFixture(
                accountA.userId(),
                "EXPORT_ZIP_A");

        AccountData dataB = createFixture(
                accountB.userId(),
                "EXPORT_ZIP_B");

        // Include an owned company without any application
        jdbc.update("""
                INSERT INTO companies (user_id, name)
                VALUES (?, ?)
                """,
                accountA.userId(),
                "EXPORT_ZIP_A_UNAPPLIED");

        // Create private experiences with questions and answers
        createPrivateExperience(
                clientA,
                dataA,
                "EXPORT_ZIP_A_EXPERIENCE");

        assertStatus(
                200,
                get(clientA, applicationPath(dataA)));

        createPrivateExperience(
                clientB,
                dataB,
                "EXPORT_ZIP_B_EXPERIENCE");

        assertStatus(
                200,
                get(clientB, applicationPath(dataB)));

        // Include CSV escaping and formula protection cases
        String noteContent =
                "=1+1, \"EXPORT_ZIP_A_NOTE_CONTENT\"\n二行目";

        Long noteA = createPrivateNote(
                clientA,
                dataA,
                "EXPORT_ZIP_A_NOTE",
                noteContent);

        Long noteB = createPrivateNote(
                clientB,
                dataB,
                "EXPORT_ZIP_B_NOTE",
                "EXPORT_ZIP_B_PRIVATE_NOTE_CONTENT");

        Long fileA = uploadTestAttachment(
                clientA,
                dataA,
                "EXPORT_ZIP_A_FILE.txt",
                "ACTUAL_BINARY_CONTENT_A");

        Long fileB = uploadTestAttachment(
                clientB,
                dataB,
                "EXPORT_ZIP_B_FILE.txt",
                "ACTUAL_BINARY_CONTENT_B");

        try {

            changeAttachmentLink(
                    clientA, dataA,
                    fileA, noteA, "link");

            changeAttachmentLink(
                    clientB, dataB,
                    fileB, noteB, "link");

            Path storedA =
                    storedAttachmentPath(fileA);

            Path storedB =
                    storedAttachmentPath(fileB);

            String hashA =
                    userRepository.findByEmail(EMAIL_A)
                        .orElseThrow()
                        .getPasswordHash();

            String hashB =
                    userRepository.findByEmail(EMAIL_B)
                        .orElseThrow()
                        .getPasswordHash();

            var before = snapshot();

            long objectsBefore =
                    storedObjectCount();

            // Ignore any client-supplied user ID
            HttpResponse<byte[]> responseA =
                    downloadExport(
                        clientA,
                        "/settings/export.zip?userId="
                            + accountB.userId());

            assertExportHeaders(
                    responseA,
                    "application/zip",
                    ".zip");

            Map<String, String> zipA =
                    readExportZip(responseA.body());

            Map<String, String> expectedMarkers =
                    Map.of(
                        "companies.csv",
                        "EXPORT_ZIP_A-COMPANY",

                        "applications.csv",
                        "EXPORT_ZIP_A-POSITION",

                        "selection_stages.csv",
                        "EXPORT_ZIP_A-STAGE",

                        "schedules.csv",
                        "EXPORT_ZIP_A-SCHEDULE",

                        "todos.csv",
                        "EXPORT_ZIP_A-TODO",

                        "experiences.csv",
                        "EXPORT_ZIP_A_EXPERIENCE-TITLE",

                        "experience_questions.csv",
                        "EXPORT_ZIP_A_EXPERIENCE-QUESTION",

                        "notes.csv",
                        "EXPORT_ZIP_A_NOTE",

                        "attachments.csv",
                        "EXPORT_ZIP_A_FILE.txt");

            // Exactly nine whitelisted CSV entries
            assertEquals(
                    expectedMarkers.keySet(),
                    zipA.keySet());

            for (var entry : expectedMarkers.entrySet()) {

                assertTrue(
                        zipA.get(entry.getKey())
                            .contains(entry.getValue()),
                        "Expected record missing: "
                            + entry.getKey());
            }

            assertTrue(
                    zipA.get("companies.csv")
                        .contains(
                            "EXPORT_ZIP_A_UNAPPLIED"));

            assertTrue(
                    zipA.get("experience_questions.csv")
                        .contains(
                            "EXPORT_ZIP_A_EXPERIENCE-ANSWER"));

            assertTrue(
                    zipA.get("experiences.csv")
                        .contains(
                            "EXPORT_ZIP_A_EXPERIENCE-REFLECTION"));

            // Preserve multiline notes with escaped quotation marks
            assertTrue(
                    zipA.get("notes.csv").contains(
                        "\"'=1+1, "
                        + "\"\"EXPORT_ZIP_A_NOTE_CONTENT\"\""
                        + "\n二行目\""));

            String attachmentCsv =
                    zipA.get("attachments.csv");

            assertTrue(
                    attachmentCsv.contains(
                        "\"" + fileA + "\","
                        + "\"" + dataA.appId() + "\","
                        + "\"" + noteA + "\","
                        + "\"EXPORT_ZIP_A_FILE.txt\""));

            // Verify that all CSV entries exclude foreign data and secrets
            for (String csv : zipA.values()) {

                assertFalse(csv.contains("EXPORT_ZIP_B"));

                assertFalse(csv.contains(hashA));
                assertFalse(csv.contains(hashB));

                assertFalse(
                        csv.contains(
                            storedA.getFileName().toString()));

                assertFalse(
                        csv.contains(
                            storedB.getFileName().toString()));

                assertFalse(
                        csv.contains("ACTUAL_BINARY_CONTENT_A"));

                assertFalse(
                        csv.contains("ACTUAL_BINARY_CONTENT_B"));
            }

            // User B must receive an independent archive
            HttpResponse<byte[]> responseB =
                    downloadExport(
                        clientB,
                        "/settings/export.zip");

            assertExportHeaders(
                    responseB,
                    "application/zip",
                    ".zip");

            Map<String, String> zipB =
                    readExportZip(responseB.body());

            assertEquals(
                    zipA.keySet(),
                    zipB.keySet());

            for (String csv : zipB.values()) {

                assertTrue(csv.contains("EXPORT_ZIP_B"));

                assertFalse(csv.contains("EXPORT_ZIP_A"));
            }

            assertTrue(
                    zipB.get("experience_questions.csv")
                        .contains(
                            "EXPORT_ZIP_B_EXPERIENCE-ANSWER"));

            // Export operations must not change data or storage
            assertEquals(before, snapshot());

            assertEquals(
                    objectsBefore,
                    storedObjectCount());

            assertEquals(
                    "ACTUAL_BINARY_CONTENT_A",
                    Files.readString(storedA));

            assertEquals(
                    "ACTUAL_BINARY_CONTENT_B",
                    Files.readString(storedB));

        } finally {

            deleteTestAttachment(
                    clientA, dataA, fileA);

            deleteTestAttachment(
                    clientB, dataB, fileB);
        }
    }

    // Test 46: protect export endpoints and support empty accounts
    @Test
    void protectsExportsAndSupportsEmptyAccounts()
            throws Exception {

        HttpClient anonymous =
                newClient();

        assertEquals(
                302,
                downloadExport(
                    anonymous,
                    "/applications/export.csv")
                    .statusCode());

        assertEquals(
                302,
                downloadExport(
                    anonymous,
                    "/settings/export.zip")
                    .statusCode());

        String email =
                "empty-export@example.test";

        String password =
                "SyntheticExportPassword123";

        AppUser emptyAccount =
                userRepository.saveAndFlush(
                    new AppUser(
                        email,
                        passwordEncoder.encode(password),
                        "Empty Export Test"));

        try {

            HttpClient client =
                    login(email, password);

            HttpResponse<byte[]> csvResponse =
                    downloadExport(
                        client,
                        "/applications/export.csv?userId="
                            + accountA.userId());

            assertExportHeaders(
                    csvResponse,
                    "text/csv",
                    ".csv");

            String csv = new String(
                    csvResponse.body(),
                    StandardCharsets.UTF_8);

            assertEquals(
                    1L,
                    csv.lines().count());

            HttpResponse<byte[]> zipResponse =
                    downloadExport(
                        client,
                        "/settings/export.zip?userId="
                            + accountA.userId());

            assertExportHeaders(
                    zipResponse,
                    "application/zip",
                    ".zip");

            Map<String, String> files =
                    readExportZip(zipResponse.body());

            assertEquals(9, files.size());

            // Every file must contain headers but no business rows
            for (String entry : files.values()) {

                assertEquals(
                        1L,
                        entry.lines().count());

                assertFalse(
                        entry.contains(accountA.marker()));

                assertFalse(
                        entry.contains(accountB.marker()));
            }

        } finally {

            userRepository.deleteById(
                    emptyAccount.getId());
        }
    }

}
