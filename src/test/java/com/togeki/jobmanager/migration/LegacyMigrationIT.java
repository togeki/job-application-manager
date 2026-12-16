package com.togeki.jobmanager.migration;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(
    named = "JOBMANAGER_LEGACY_MIGRATION_TEST",
    matches = "true")
class LegacyMigrationIT {

    private static final String URL =
            "jdbc:mysql://127.0.0.1:3310/"
            + "jobmanager_migration_test?tinyInt1isBit=false";

    private static final String DATABASE =
            "jobmanager_migration_test";

    private static final String DATABASE_USER =
            "jobmanager_migration";

    private static final String OWNER_EMAIL =
            "legacy-owner@example.test";

    private static final List<String> LEGACY_TABLES =
            List.of(
                "companies",
                "applications",
                "selection_stages",
                "schedules",
                "todos",
                "notes",
                "attachments");


    @Test
    void migratesLegacyV2WithoutLosingRecords()
            throws SQLException {

        String databasePassword =
                requireEnv("MIGRATION_DB_PASSWORD");

        String ownerPassword =
                requireEnv("MIGRATION_OWNER_PASSWORD");

        assertTrue(
                ownerPassword.length() >= 12
                && ownerPassword.getBytes(
                    java.nio.charset.StandardCharsets.UTF_8
                ).length <= 72,
                "Invalid rehearsal account password.");

        Map<String, TableSnapshot> before;

        // 1. Verify the isolated V2 database
        try (Connection connection =
                connect(databasePassword)) {

            verifyDatabase(connection);

            assertHistory(
                    connection,
                    List.of("1", "2"));

            assertEquals(
                    0L,
                    queryLong(
                        connection,
                        """
                        SELECT COUNT(*)
                        FROM information_schema.tables
                        WHERE table_schema = DATABASE()
                          AND table_name = 'users'
                        """));

            // Do not assume that legacy attachment files are available.
            // A database with attachment records needs a separate
            // physical storage recovery procedure.
            assertEquals(
                    0L,
                    queryLong(
                        connection,
                        "SELECT COUNT(*) FROM attachments"),
                    "Legacy attachments require separate storage recovery.");

            before = snapshot(connection);

            System.out.println(
                    "Verified isolated legacy V2 database.");

            printCounts("Before migration", before);
        }


        // 2. Apply V3 and V4 only
        flyway(databasePassword, "4").migrate();

        try (Connection connection =
                connect(databasePassword)) {

            verifyDatabase(connection);

            assertHistory(
                    connection,
                    List.of("1", "2", "3", "4"));

            assertEquals(
                    0L,
                    queryLong(
                        connection,
                        "SELECT COUNT(*) FROM users"));

            // Create the single owner required by V5
            String passwordHash =
                    new BCryptPasswordEncoder(12)
                        .encode(ownerPassword);

            try (var statement =
                    connection.prepareStatement("""
                        INSERT INTO users
                            (email, password_hash,
                             display_name, role)
                        VALUES (?, ?, ?, 'USER')
                        """)) {

                statement.setString(
                        1, OWNER_EMAIL);

                statement.setString(
                        2, passwordHash);

                statement.setString(
                        3, "移行テストユーザー");

                assertEquals(
                        1,
                        statement.executeUpdate());
            }

            assertEquals(
                    1L,
                    queryLong(
                        connection,
                        "SELECT COUNT(*) FROM users"));
        }

        System.out.println(
                "V4 completed. Rehearsal owner created.");


        // 3. Apply the remaining migrations
        Flyway latest =
                flyway(databasePassword, "7");

        latest.migrate();

        latest.validate();


        // 4. Verify history, ownership and original data
        try (Connection connection =
                connect(databasePassword)) {

            verifyDatabase(connection);

            assertHistory(
                    connection,
                    List.of(
                        "1", "2", "3", "4",
                        "5", "6", "7"));

            assertEquals(
                    1L,
                    queryLong(
                        connection,
                        "SELECT COUNT(*) FROM users"));

            long ownerId =
                    queryLong(
                        connection,
                        """
                        SELECT id
                        FROM users
                        WHERE email = 'legacy-owner@example.test'
                        """);

            assertEquals(
                    0L,
                    queryLong(
                        connection,
                        """
                        SELECT COUNT(*)
                        FROM companies
                        WHERE user_id IS NULL
                           OR user_id <> (
                               SELECT id
                               FROM users
                               WHERE email =
                                   'legacy-owner@example.test'
                           )
                        """));

            assertEquals(
                    0L,
                    queryLong(
                        connection,
                        """
                        SELECT COUNT(*)
                        FROM applications
                        WHERE user_id IS NULL
                           OR user_id <> (
                               SELECT id
                               FROM users
                               WHERE email =
                                   'legacy-owner@example.test'
                           )
                        """));

            assertEquals(
                    0L,
                    queryLong(
                        connection,
                        """
                        SELECT COUNT(*)
                        FROM applications a
                        JOIN companies c
                            ON c.id = a.company_id
                        WHERE a.user_id <> c.user_id
                        """));

            // Compare all original columns and all legacy records
            Map<String, TableSnapshot> after =
                    snapshot(connection);

            for (String table : LEGACY_TABLES) {

                assertTrue(
                        before.get(table)
                            .equals(after.get(table)),
                        "Legacy data changed: " + table);
            }

            // New private and shared experience tables must be empty
            for (String table : List.of(
                    "experiences",
                    "experience_questions",
                    "experience_posts",
                    "experience_post_questions")) {

                assertEquals(
                        0L,
                        queryLong(
                            connection,
                            "SELECT COUNT(*) FROM " + table));
            }

            printCounts("After migration", after);

            System.out.println(
                    "Owner ID: " + ownerId);

            System.out.println(
                    "V2 -> V7 migration completed successfully.");

            System.out.println(
                    "All legacy records and original columns preserved.");
        }
    }


    private Connection connect(String password)
            throws SQLException {

        return DriverManager.getConnection(
                URL,
                DATABASE_USER,
                password);
    }


    private void verifyDatabase(Connection connection)
            throws SQLException {

        try (var statement = connection.createStatement();
             var result = statement.executeQuery(
                    "SELECT DATABASE()")) {

            assertTrue(result.next());

            assertEquals(
                    DATABASE,
                    result.getString(1),
                    "Unexpected database. Migration aborted.");
        }
    }


    private Flyway flyway(
            String password,
            String target) {

        return Flyway.configure()

                .dataSource(
                    URL,
                    DATABASE_USER,
                    password)

                .locations(
                    "classpath:db/migration")

                .target(
                    MigrationVersion.fromVersion(target))

                .cleanDisabled(true)

                .load();
    }


    private void assertHistory(
            Connection connection,
            List<String> expectedVersions)
            throws SQLException {

        assertEquals(
                0L,
                queryLong(
                    connection,
                    """
                    SELECT COUNT(*)
                    FROM flyway_schema_history
                    WHERE success = 0
                    """),
                "Failed Flyway history entries exist.");

        List<String> versions =
                new ArrayList<>();

        try (var statement = connection.createStatement();
             var result = statement.executeQuery("""
                    SELECT version
                    FROM flyway_schema_history
                    WHERE version IS NOT NULL
                    ORDER BY installed_rank
                    """)) {

            while (result.next()) {

                versions.add(
                        result.getString(1));
            }
        }

        assertEquals(
                expectedVersions,
                versions);
    }


    private long queryLong(
            Connection connection,
            String sql)
            throws SQLException {

        try (var statement = connection.createStatement();
             var result = statement.executeQuery(sql)) {

            assertTrue(result.next());

            return result.getLong(1);
        }
    }


    // Keep legacy data in memory without printing private contents
    private record TableSnapshot(
            List<String> columns,
            List<List<String>> rows) {
    }


    private Map<String, TableSnapshot> snapshot(
            Connection connection)
            throws SQLException {

        Map<String, TableSnapshot> tables =
                new LinkedHashMap<>();

        for (String table : LEGACY_TABLES) {

            List<String> columns =
                    new ArrayList<>();

            List<Integer> columnIndexes =
                    new ArrayList<>();

            List<List<String>> rows =
                    new ArrayList<>();

            try (var statement =
                    connection.createStatement();

                 var result =
                    statement.executeQuery(
                        "SELECT * FROM "
                        + table
                        + " ORDER BY id")) {

                var metadata =
                        result.getMetaData();

                for (int i = 1;
                        i <= metadata.getColumnCount();
                        i++) {

                    String name =
                            metadata.getColumnName(i);

                    // V5 adds only this ownership column
                    // to the existing legacy tables.
                    if (("companies".equals(table)
                            || "applications".equals(table))
                            && "user_id".equalsIgnoreCase(name)) {

                        continue;
                    }

                    columns.add(name);
                    columnIndexes.add(i);
                }

                while (result.next()) {

                    List<String> row =
                            new ArrayList<>();

                    for (Integer index : columnIndexes) {

                        row.add(
                                result.getString(index));
                    }

                    rows.add(row);
                }
            }

            tables.put(
                    table,
                    new TableSnapshot(
                        columns,
                        rows));
        }

        return tables;
    }


    private void printCounts(
            String label,
            Map<String, TableSnapshot> tables) {

        System.out.println(label + ":");

        for (var entry : tables.entrySet()) {

            System.out.println(
                    "  "
                    + entry.getKey()
                    + ": "
                    + entry.getValue().rows().size());
        }
    }


    private String requireEnv(String name) {

        String value =
                System.getenv(name);

        if (value == null || value.isBlank()) {

            throw new IllegalStateException(
                    "Missing environment variable: " + name);
        }

        return value;
    }
}
