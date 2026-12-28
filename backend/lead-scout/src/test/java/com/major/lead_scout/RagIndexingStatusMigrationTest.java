package com.major.lead_scout;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RagIndexingStatusMigrationTest {
    @Test
    void upgradesExistingRunsWithoutLosingDataAndIsSafeOnRestart() throws Exception {
        String url = "jdbc:h2:mem:migration-" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try (var connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE search_runs (
                        id BIGINT PRIMARY KEY,
                        status VARCHAR(30) NOT NULL,
                        rag_successful_count INT NOT NULL DEFAULT 0,
                        rag_failed_count INT NOT NULL DEFAULT 0,
                        rag_skipped_count INT NOT NULL DEFAULT 0,
                        rag_queued_count INT NOT NULL DEFAULT 0,
                        rag_running_count INT NOT NULL DEFAULT 0
                    )
                    """);
            statement.execute("""
                    CREATE TABLE rag_indexing_jobs (
                        id BIGINT PRIMARY KEY,
                        owner_id BIGINT,
                        company_id BIGINT,
                        pipeline_run_id BIGINT,
                        status VARCHAR(20) NOT NULL,
                        next_attempt_at TIMESTAMP,
                        updated_at TIMESTAMP
                    )
                    """);
            statement.execute("CREATE TABLE lead_qualifications (id BIGINT PRIMARY KEY)");
            statement.execute("""
                    INSERT INTO search_runs
                        (id, status, rag_successful_count, rag_failed_count)
                    VALUES (7, 'COMPLETED', 0, 0), (8, 'COMPLETED', 1, 0)
                    """);
            statement.execute("""
                    INSERT INTO rag_indexing_jobs (id, pipeline_run_id, status)
                    VALUES (1, 7, 'COMPLETED'), (2, 7, 'FAILED')
                    """);
        }

        Flyway flyway = Flyway.configure()
                .dataSource(url, "sa", "")
                .locations("classpath:db/migration-h2")
                .baselineOnMigrate(true)
                .baselineVersion("13")
                .load();
        flyway.migrate();
        flyway.migrate();

        try (var connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("""
                     SELECT id, status, rag_indexing_status
                     FROM search_runs ORDER BY id
                     """)) {
            assertEquals(2, countRows(connection));
            assertTrue(rows.next());
            assertEquals(7L, rows.getLong("id"));
            assertEquals("COMPLETED", rows.getString("status"));
            assertEquals("PARTIALLY_COMPLETED", rows.getString("rag_indexing_status"));
            assertTrue(rows.next());
            assertEquals(8L, rows.getLong("id"));
            assertEquals("COMPLETED", rows.getString("rag_indexing_status"));
            assertFalse(rows.next());
        }
        try (var connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO search_runs (id, status) VALUES (11, 'COMPLETED')
                    """);
            try (ResultSet column = statement.executeQuery("""
                    SELECT is_nullable, column_default
                    FROM information_schema.columns
                    WHERE table_name = 'search_runs'
                      AND column_name = 'rag_indexing_status'
                    """)) {
                assertTrue(column.next());
                assertEquals("NO", column.getString("is_nullable"));
                assertEquals("'SKIPPED'", column.getString("column_default"));
            }
            try (ResultSet inserted = statement.executeQuery("""
                    SELECT rag_indexing_status FROM search_runs WHERE id = 11
                    """)) {
                assertTrue(inserted.next());
                assertEquals("SKIPPED", inserted.getString(1));
            }
            try (ResultSet column = statement.executeQuery("""
                    SELECT is_nullable
                    FROM information_schema.columns
                    WHERE table_name = 'lead_qualifications'
                      AND column_name = 'criteria_assessment_json'
                    """)) {
                assertTrue(column.next());
                assertEquals("YES", column.getString(1));
            }
        }
    }

    @Test
    void javaMigrationBackfillsBeforeEnforcingNotNull() throws Exception {
        String url = "jdbc:h2:mem:java-migration-" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try (var connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE search_runs (
                        id BIGINT PRIMARY KEY,
                        rag_successful_count INT NOT NULL DEFAULT 0,
                        rag_failed_count INT NOT NULL DEFAULT 0,
                        rag_skipped_count INT NOT NULL DEFAULT 0,
                        rag_queued_count INT NOT NULL DEFAULT 0,
                        rag_running_count INT NOT NULL DEFAULT 0,
                        rag_indexing_status VARCHAR(30) NOT NULL DEFAULT 'SKIPPED'
                    )
                    """);
            statement.execute("""
                    CREATE TABLE rag_indexing_jobs (
                        id BIGINT PRIMARY KEY,
                        owner_id BIGINT,
                        company_id BIGINT,
                        pipeline_run_id BIGINT,
                        status VARCHAR(20) NOT NULL,
                        next_attempt_at TIMESTAMP,
                        updated_at TIMESTAMP
                    )
                    """);
            statement.execute("""
                    CREATE TABLE lead_qualifications (
                        id BIGINT PRIMARY KEY
                    )
                    """);
            statement.execute("""
                    INSERT INTO search_runs (id, rag_successful_count, rag_failed_count)
                    VALUES (9, 2, 0), (10, 0, 1)
                    """);
            statement.execute("""
                    INSERT INTO rag_indexing_jobs (id, pipeline_run_id, status)
                    VALUES (1, 9, 'RUNNING'), (2, 10, 'FAILED')
                    """);
        }

        Flyway.configure()
                .dataSource(url, "sa", "")
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .baselineVersion("13")
                .load()
                .migrate();

        try (var connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("""
                     SELECT id, rag_indexing_status
                     FROM search_runs ORDER BY id
                     """)) {
            assertTrue(rows.next());
            assertEquals(9L, rows.getLong("id"));
            assertEquals("RUNNING", rows.getString("rag_indexing_status"));
            assertTrue(rows.next());
            assertEquals(10L, rows.getLong("id"));
            assertEquals("FAILED", rows.getString("rag_indexing_status"));
            assertFalse(rows.next());
        }
        try (var connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement();
             ResultSet column = statement.executeQuery("""
                     SELECT is_nullable
                     FROM information_schema.columns
                     WHERE table_name = 'lead_qualifications'
                       AND column_name = 'criteria_assessment_json'
                     """)) {
            assertTrue(column.next());
            assertEquals("YES", column.getString("is_nullable"));
        }
    }

    private int countRows(java.sql.Connection connection) throws Exception {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM search_runs")) {
            result.next();
            return result.getInt(1);
        }
    }
}
