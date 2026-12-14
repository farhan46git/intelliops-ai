package com.intelliops.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

public final class LogSanitizer {

    private static final Pattern BEARER_PATTERN = Pattern.compile(
            "(?i)(Bearer\\s+)[A-Za-z0-9\\-._~+/]+=*");
    private static final Pattern JWT_PATTERN = Pattern.compile(
            "\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\b");
    private static final Pattern GOOGLE_KEY_PATTERN = Pattern.compile(
            "\\bAIza[0-9A-Za-z\\-_]{20,}\\b");
    private static final Pattern SECRET_KV_PATTERN = Pattern.compile(
            "(?i)\\b(password|passwd|pwd|secret|api_key|apikey|token|access_token|refresh_token)\\s*([:=])\\s*(\"[^\"]*\"|'[^']*'|[^\\s,;]+)");
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "\\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\b");
    private static final Pattern IP_PATTERN = Pattern.compile(
            "\\b\\d{1,3}(?:\\.\\d{1,3}){3}\\b");
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b");

    private LogSanitizer() {
    }

    public static String redactSensitiveData(String input) {
        if (input == null || input.isBlank()) {
            return input;
        }
        String sanitized = BEARER_PATTERN.matcher(input).replaceAll("$1[REDACTED]");
        sanitized = JWT_PATTERN.matcher(sanitized).replaceAll("[REDACTED_JWT]");
        sanitized = GOOGLE_KEY_PATTERN.matcher(sanitized).replaceAll("[REDACTED_API_KEY]");
        sanitized = SECRET_KV_PATTERN.matcher(sanitized).replaceAll("$1$2[REDACTED]");
        return sanitized;
    }

    public static String computeFingerprint(String serviceName, String message) {
        String normalizedService = serviceName == null ? "" : serviceName.trim().toLowerCase(Locale.ROOT);
        String normalizedMsg = message == null ? "" : message.trim().toLowerCase(Locale.ROOT);

        normalizedMsg = UUID_PATTERN.matcher(normalizedMsg).replaceAll("<uuid>");
        normalizedMsg = IP_PATTERN.matcher(normalizedMsg).replaceAll("<ip>");
        normalizedMsg = EMAIL_PATTERN.matcher(normalizedMsg).replaceAll("<email>");
        normalizedMsg = normalizedMsg.replaceAll("\\s+", " ").trim();

        String raw = normalizedService + "::" + normalizedMsg;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            return Integer.toHexString(raw.hashCode());
        }
    }
}