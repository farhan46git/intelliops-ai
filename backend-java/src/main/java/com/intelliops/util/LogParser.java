package com.intelliops.util;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LogParser {

    public static final Set<String> VALID_LEVELS = Set.of(
            "TRACE", "DEBUG", "INFO", "WARN", "ERROR", "FATAL", "CRITICAL");

    private static final Pattern LEVEL_PREFIX_PATTERN = Pattern.compile(
            "(?i)(?:^|\\s|\\[)(TRACE|DEBUG|INFO|WARN|WARNING|ERROR|FATAL|CRITICAL)(?:\\s|\\]|\\:)");
    private static final Pattern HTTP_STATUS_PATTERN = Pattern.compile(
            "(?i)(?:HTTP\\s+Status:\\s*|HTTP\\s+)([1-5]\\d{2})\\b");
    private static final Pattern ENDPOINT_PATTERN = Pattern.compile(
            "(?i)(?:Endpoint:\\s*|\\b(?:GET|POST|PUT|DELETE|PATCH)\\s+)(/[^\\s,|\"']+)");
    private static final Pattern EXCEPTION_PATTERN = Pattern.compile(
            "(?i)(?:Exception:\\s*)?([a-zA-Z0-9_.]+(?:Exception|Error))\\b");
    private static final Pattern REQUEST_ID_PATTERN = Pattern.compile(
            "(?i)(?:Request\\s*ID|requestId|request_id)\\s*[:=]\\s*([A-Za-z0-9\\-_]+)");
    private static final Pattern TRACE_ID_PATTERN = Pattern.compile(
            "(?i)(?:Trace\\s*ID|traceId|trace_id)\\s*[:=]\\s*([A-Za-z0-9\\-_]+)");

    private LogParser() {
    }

    public static String resolveLogLevel(String providedLevel, String message) {
        if (providedLevel != null && !providedLevel.isBlank()) {
            String normalized = providedLevel.trim().toUpperCase(Locale.ROOT);
            if ("WARNING".equals(normalized)) {
                normalized = "WARN";
            }
            if (!VALID_LEVELS.contains(normalized)) {
                throw new IllegalArgumentException(
                        "Invalid log level. Allowed: TRACE, DEBUG, INFO, WARN, ERROR, FATAL, CRITICAL");
            }
            return normalized;
        }

        if (message == null || message.isBlank()) {
            return "INFO";
        }

        Matcher prefixMatcher = LEVEL_PREFIX_PATTERN.matcher(message);
        if (prefixMatcher.find()) {
            String matched = prefixMatcher.group(1).toUpperCase(Locale.ROOT);
            return "WARNING".equals(matched) ? "WARN" : matched;
        }

        String lower = message.toLowerCase(Locale.ROOT);
        if (lower.contains("fatal") || lower.contains("outofmemory") || lower.contains("exhausted")) {
            return "CRITICAL";
        }
        if (lower.contains("error") || lower.contains("exception")
                || lower.contains("failed") || lower.contains("timeout")) {
            return "ERROR";
        }
        if (lower.contains("warn") || lower.contains("slow")
                || lower.contains("delayed") || lower.contains("retry")) {
            return "WARN";
        }
        if (lower.contains("debug")) {
            return "DEBUG";
        }
        if (lower.contains("trace")) {
            return "TRACE";
        }
        return "INFO";
    }

    public static Integer extractHttpStatus(Integer explicitStatus, String message) {
        if (explicitStatus != null) {
            return explicitStatus;
        }
        if (message == null) {
            return null;
        }
        Matcher m = HTTP_STATUS_PATTERN.matcher(message);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public static String extractEndpoint(String explicitEndpoint, String message) {
        if (explicitEndpoint != null && !explicitEndpoint.isBlank()) {
            return truncate(explicitEndpoint.trim(), 255);
        }
        if (message == null) {
            return null;
        }
        Matcher m = ENDPOINT_PATTERN.matcher(message);
        return m.find() ? truncate(m.group(1).trim(), 255) : null;
    }

    public static String extractExceptionName(String explicitException, String message) {
        if (explicitException != null && !explicitException.isBlank()) {
            return truncate(explicitException.trim(), 150);
        }
        if (message == null) {
            return null;
        }
        Matcher m = EXCEPTION_PATTERN.matcher(message);
        return m.find() ? truncate(m.group(1).trim(), 150) : null;
    }

    public static String extractRequestId(String explicitRequestId, String message) {
        if (explicitRequestId != null && !explicitRequestId.isBlank()) {
            return truncate(explicitRequestId.trim(), 80);
        }
        if (message == null) {
            return null;
        }
        Matcher m = REQUEST_ID_PATTERN.matcher(message);
        return m.find() ? truncate(m.group(1).trim(), 80) : null;
    }

    public static String extractTraceId(String explicitTraceId, String message) {
        if (explicitTraceId != null && !explicitTraceId.isBlank()) {
            return truncate(explicitTraceId.trim(), 80);
        }
        if (message == null) {
            return null;
        }
        Matcher m = TRACE_ID_PATTERN.matcher(message);
        return m.find() ? truncate(m.group(1).trim(), 80) : null;
    }

    private static String truncate(String val, int maxLen) {
        return val.length() > maxLen ? val.substring(0, maxLen) : val;
    }
}