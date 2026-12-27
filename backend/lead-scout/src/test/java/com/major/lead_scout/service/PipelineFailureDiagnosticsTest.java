package com.major.lead_scout.service;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class PipelineFailureDiagnosticsTest {
    @Test
    void extractsDatabaseConstraintAndSqlStateWithoutReturningDriverDetailsToUsers() {
        SQLException sql = new SQLException("Duplicate row for a private value", "23000");
        ConstraintViolationException constraint =
                new ConstraintViolationException("Integrity violation", sql, "insert", "uk_rag_chunk");
        DataIntegrityViolationException failure =
                new DataIntegrityViolationException("Database write failed", constraint);

        assertEquals("23000", PipelineFailureDiagnostics.sqlState(failure));
        assertEquals("uk_rag_chunk", PipelineFailureDiagnostics.constraintName(failure));
        assertEquals("Database constraint violation (uk_rag_chunk).",
                PipelineFailureDiagnostics.safeMessage(failure));
        assertFalse(PipelineFailureDiagnostics.safeMessage(failure).contains("private value"));
    }

    @Test
    void redactsCredentialsFromFrontendSafeFailureMessages() {
        assertEquals("provider rejected apiKey\":\"[redacted]",
                PipelineFailureDiagnostics.safeMessage("provider rejected apiKey\":\"sensitive-value"));
    }

    @Test
    void extractsProviderHttpStatusFromNestedCauses() {
        RuntimeException failure = new IllegalStateException("request failed",
                new IllegalStateException("LLM provider returned HTTP 429"));

        assertEquals(429, PipelineFailureDiagnostics.httpStatus(failure));
        assertEquals("HTTP_ERROR", PipelineFailureDiagnostics.failureCategory(failure));
    }
}
