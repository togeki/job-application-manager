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
                "experience_questions").contains(table)) {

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
                "experience_questions")) {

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

}
