package com.major.lead_scout.service;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PipelineFailureDiagnostics {
    private static final Pattern SECRET = Pattern.compile(
            "(?i)(api[-_ ]?key|authorization|bearer|password|secret|token)([\"']?\\s*[:=]\\s*[\"']?)([^\\s,;\"'}]+)");
    private static final Pattern HTTP_STATUS = Pattern.compile("\\bHTTP\\s+(\\d{3})\\b");

    private PipelineFailureDiagnostics() {}

    public static String safeMessage(Throwable failure) {
        if (failure instanceof DataIntegrityViolationException) {
            String constraint = constraintName(failure);
            return constraint == null ? "Database constraint violation."
                    : "Database constraint violation (" + constraint + ").";
        }
        return safeMessage(failure.getMessage());
    }

    public static String safeMessage(String message) {
        if (message == null || message.isBlank()) return "Pipeline stage failed.";
        Matcher matcher = SECRET.matcher(message);
        String sanitized = matcher.replaceAll("$1$2[redacted]")
                .replaceAll("[\\r\\n\\t]+", " ").trim();
        return sanitized.substring(0, Math.min(sanitized.length(), 500));
    }

    public static String sqlState(Throwable failure) {
        for (Throwable current = failure; current != null; current = current.getCause()) {
            if (current instanceof SQLException sqlException && sqlException.getSQLState() != null) {
                return sqlException.getSQLState();
            }
            if (current instanceof ConstraintViolationException constraint
                    && constraint.getSQLState() != null) {
                return constraint.getSQLState();
            }
        }
        return null;
    }

    public static String constraintName(Throwable failure) {
        for (Throwable current = failure; current != null; current = current.getCause()) {
            if (current instanceof ConstraintViolationException constraint
                    && constraint.getConstraintName() != null) {
                return constraint.getConstraintName();
            }
        }
        return null;
    }

    public static Integer httpStatus(Throwable failure) {
        for (Throwable current = failure; current != null; current = current.getCause()) {
            if (current.getMessage() == null) continue;
            Matcher matcher = HTTP_STATUS.matcher(current.getMessage());
            if (matcher.find()) return Integer.parseInt(matcher.group(1));
        }
        return null;
    }

    public static String failureCategory(Throwable failure) {
        if (httpStatus(failure) != null) return "HTTP_ERROR";
        String message = failure.getMessage();
        if (message == null) return "PROVIDER_ERROR";
        if (message.contains("JSON") || message.contains("json") || message.contains("parse")) {
            return "PARSING_ERROR";
        }
        if (message.contains("timed out") || message.contains("timeout")) return "TIMEOUT";
        return "PROVIDER_ERROR";
    }
}
