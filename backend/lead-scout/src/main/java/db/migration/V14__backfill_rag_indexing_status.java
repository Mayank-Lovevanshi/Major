package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class V14__backfill_rag_indexing_status extends BaseJavaMigration {
    private static final String TABLE_NAME = "search_runs";
    private static final String STATUS_COLUMN = "rag_indexing_status";

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        if (!hasColumn(connection.getMetaData(), TABLE_NAME, STATUS_COLUMN)) {
            execute(connection, "ALTER TABLE search_runs ADD COLUMN rag_indexing_status VARCHAR(30)");
        } else if (connection.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("h2")) {
            execute(connection, "ALTER TABLE search_runs ALTER COLUMN rag_indexing_status DROP NOT NULL");
        } else {
            execute(connection, "ALTER TABLE search_runs MODIFY COLUMN rag_indexing_status "
                    + "VARCHAR(30) NULL DEFAULT 'SKIPPED'");
        }

        Map<Long, JobCounts> jobsByRun = hasTable(connection.getMetaData(), "rag_indexing_jobs")
                ? loadJobCounts(connection) : Map.of();
        try (Statement statement = connection.createStatement();
             ResultSet runs = statement.executeQuery("""
                     SELECT id, rag_successful_count, rag_failed_count, rag_skipped_count,
                            rag_queued_count, rag_running_count
                     FROM search_runs
                     """);
             Statement update = connection.createStatement()) {
            while (runs.next()) {
                long runId = runs.getLong("id");
                JobCounts jobs = jobsByRun.get(runId);
                int successful = jobs == null ? runs.getInt("rag_successful_count") : jobs.completed;
                int failed = jobs == null ? runs.getInt("rag_failed_count") : jobs.failed;
                int queued = jobs == null ? runs.getInt("rag_queued_count") : jobs.pending;
                int running = jobs == null ? runs.getInt("rag_running_count") : jobs.running;
                String status = resolveStatus(successful, failed, queued, running);
                update.executeUpdate("UPDATE search_runs SET rag_indexing_status = '"
                        + status + "' WHERE id = " + runId);
            }
        }

        if (connection.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("h2")) {
            execute(connection, "ALTER TABLE search_runs ALTER COLUMN rag_indexing_status "
                    + "SET DEFAULT 'SKIPPED'");
            execute(connection, "ALTER TABLE search_runs ALTER COLUMN rag_indexing_status SET NOT NULL");
        } else {
            execute(connection, "ALTER TABLE search_runs MODIFY COLUMN rag_indexing_status "
                    + "VARCHAR(30) NOT NULL DEFAULT 'SKIPPED'");
        }
    }

    private Map<Long, JobCounts> loadJobCounts(Connection connection) throws Exception {
        Map<Long, JobCounts> countsByRun = new HashMap<>();
        try (Statement statement = connection.createStatement();
             ResultSet jobs = statement.executeQuery(
                     "SELECT pipeline_run_id, status FROM rag_indexing_jobs WHERE pipeline_run_id IS NOT NULL")) {
            while (jobs.next()) {
                JobCounts counts = countsByRun.computeIfAbsent(jobs.getLong("pipeline_run_id"),
                        ignored -> new JobCounts());
                switch (jobs.getString("status")) {
                    case "PENDING" -> counts.pending++;
                    case "RUNNING" -> counts.running++;
                    case "COMPLETED" -> counts.completed++;
                    case "FAILED" -> counts.failed++;
                    default -> { }
                }
            }
        }
        return countsByRun;
    }

    private String resolveStatus(int successful, int failed, int queued, int running) {
        if (running > 0) return "RUNNING";
        if (queued > 0) return "PENDING";
        if (failed > 0 && successful > 0) return "PARTIALLY_COMPLETED";
        if (failed > 0) return "FAILED";
        if (successful > 0) return "COMPLETED";
        return "SKIPPED";
    }

    private boolean hasTable(DatabaseMetaData metadata, String tableName) throws Exception {
        return hasMetadataMatch(metadata, tableName, null);
    }

    private boolean hasColumn(DatabaseMetaData metadata, String tableName, String columnName)
            throws Exception {
        return hasMetadataMatch(metadata, tableName, columnName);
    }

    private boolean hasMetadataMatch(DatabaseMetaData metadata, String tableName, String columnName)
            throws Exception {
        String catalog = metadata.getConnection().getCatalog();
        try (ResultSet tables = metadata.getTables(catalog, null, "%", new String[]{"TABLE"})) {
            while (tables.next()) {
                if (!tableName.equalsIgnoreCase(tables.getString("TABLE_NAME"))) continue;
                if (columnName == null) return true;
                try (ResultSet columns = metadata.getColumns(catalog, tables.getString("TABLE_SCHEM"),
                        tables.getString("TABLE_NAME"), "%")) {
                    while (columns.next()) {
                        if (columnName.equalsIgnoreCase(columns.getString("COLUMN_NAME"))) return true;
                    }
                }
            }
        }
        return false;
    }

    private void execute(Connection connection, String sql) throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static final class JobCounts {
        private int pending;
        private int running;
        private int completed;
        private int failed;
    }
}
