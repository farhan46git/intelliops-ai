package com.intelliops.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogSanitizerTest {

    @Test
    void redactSensitiveData_shouldMaskTokensPasswordsAndApiKeys() {
        String raw = "Auth failed password=mySecret123 Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abcdefghi.jklmnopqr api_key=AIzaSyDummyTestKey1234567890";
        String sanitized = LogSanitizer.redactSensitiveData(raw);

        assertFalse(sanitized.contains("mySecret123"));
        assertFalse(sanitized.contains("eyJhbGciOiJIUzI1NiJ9"));
        assertFalse(sanitized.contains("AIzaSyDummyTestKey1234567890"));
        assertTrue(sanitized.contains("[REDACTED]"));
    }

    @Test
    void computeFingerprint_shouldNormalizeDynamicIpsAndEmails() {
        String fp1 = LogSanitizer.computeFingerprint("auth-service", "Login failed for farhan@example.com from 10.0.2.88");
        String fp2 = LogSanitizer.computeFingerprint("auth-service", "Login failed for ali@example.com from 192.168.1.12");

        assertEquals(fp1, fp2);
        assertEquals(64, fp1.length());
    }
}