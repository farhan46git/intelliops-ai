package com.intelliops.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LogParserTest {

    @Test
    void resolveLogLevel_shouldRespectWarnPrefixEvenWithExceptionName() {
        String msg = "2026-12-14 19:30:45 WARN [OrderController] API rate limit exceeded Exception: RateLimitExceededException HTTP 429";
        assertEquals("WARN", LogParser.resolveLogLevel(null, msg));
        assertEquals(429, LogParser.extractHttpStatus(null, msg));
    }

    @Test
    void extractMetadata_shouldParseEndpointExceptionAndRequestId() {
        String msg = "ERROR [UserService] Endpoint: GET /api/users/profile HTTP Status: 500 Exception: java.lang.NullPointerException Request ID: REQ-ROUND3-003";
        assertEquals("/api/users/profile", LogParser.extractEndpoint(null, msg));
        assertEquals("java.lang.NullPointerException", LogParser.extractExceptionName(null, msg));
        assertEquals(500, LogParser.extractHttpStatus(null, msg));
        assertEquals("REQ-ROUND3-003", LogParser.extractRequestId(null, msg));
    }
}