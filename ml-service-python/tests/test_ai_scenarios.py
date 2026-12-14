import pytest
from fastapi.testclient import TestClient
from app.main import app

client = TestClient(app)


@pytest.mark.parametrize(
    "service,level,msg,latency,expected_cat,expected_sev",
    [
        ("auth-service", "ERROR", "Login failed: InvalidCredentialsException. HTTP 401 Unauthorized. Invalid username or password.", 250, "AUTHENTICATION_ERROR", "LOW"),
        ("database-service", "ERROR", "java.sql.SQLNonTransientConnectionException: Could not connect to MySQL database at 127.0.0.1:3306. Connection refused.", 500, "DATABASE_ERROR", "CRITICAL"),
        ("database-service", "ERROR", "Access denied for user 'root'@'localhost' (using password: YES)", 120, "DATABASE_ERROR", "HIGH"),
        ("order-service", "ERROR", "NullPointerException in OrderProcessor.calculateTotal()", 90, "APPLICATION_EXCEPTION", "MEDIUM"),
        ("payment-service", "ERROR", "RestClient read timed out after 8000ms calling gateway", 8100, "PERFORMANCE_TIMEOUT", "HIGH"),
        ("api-gateway", "WARN", "HTTP 404 Not Found for /api/v1/students/999", 40, "API_ERROR", "LOW"),
        ("student-service", "ERROR", "HTTP 500 Internal Server Error during record save", 210, "APPLICATION_EXCEPTION", "HIGH"),
        ("student-service", "WARN", "HTTP 400 Bad Request: malformed JSON body", 35, "API_ERROR", "LOW"),
        ("notification-service", "ERROR", "HTTP 503 Service Unavailable: external SMS provider unreachable", 3200, "NETWORK_DEPENDENCY_ERROR", "HIGH"),
        ("report-service", "CRITICAL", "java.lang.OutOfMemoryError: Java heap space", 15000, "MEMORY_ERROR", "CRITICAL"),
        ("auth-service", "WARN", "Slow API response detected on /api/auth/login", 11500, "PERFORMANCE_TIMEOUT", "CRITICAL"),
        ("core-service", "ERROR", "Unexpected CustomWeirdFailurexyz occurred", 200, "GENERAL_ERROR", "MEDIUM"),
    ],
)
def test_ai_scenarios(service, level, msg, latency, expected_cat, expected_sev, monkeypatch):
    monkeypatch.delenv("LLM_API_KEY", raising=False)
    res = client.post(
        "/api/ai/explain-error",
        json={
            "service_name": service,
            "log_level": level,
            "message": msg,
            "response_time_ms": latency,
        },
    )
    assert res.status_code == 200
    data = res.json()
    assert data["error_category"] == expected_cat
    assert data["suggested_severity"] == expected_sev
    assert data["analysis_source"] == "FALLBACK"
    assert len(data["suggested_steps"]) > 20