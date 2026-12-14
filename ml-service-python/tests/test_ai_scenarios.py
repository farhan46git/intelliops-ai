import pytest
from fastapi.testclient import TestClient
from app.main import app

client = TestClient(app)


@pytest.mark.parametrize(
    "service,level,msg,http_status,latency,expected_cat,expected_sev",
    [
        ("auth-service", "ERROR", "User login rejected due to bad credentials", 401, 210, "AUTHENTICATION_ERROR", "LOW"),
        ("auth-service", "ERROR", "Role ADMIN required for endpoint /api/services", 403, 95, "AUTHORIZATION_ERROR", "MEDIUM"),
        ("student-service", "ERROR", "java.sql.SQLNonTransientConnectionException: Connection refused at 127.0.0.1:3306", 503, 450, "DATABASE_CONNECTION_ERROR", "HIGH"),
        ("student-service", "ERROR", "Access denied for user 'app'@'localhost' (using password: YES)", None, 110, "DATABASE_AUTH_ERROR", "HIGH"),
        ("order-service", "ERROR", "java.lang.NullPointerException: Cannot invoke String.trim() because input is null", 500, 80, "APPLICATION_EXCEPTION", "MEDIUM"),
        ("gateway-service", "ERROR", "Upstream proxy returned invalid response", 502, 1200, "NETWORK_DEPENDENCY_ERROR", "HIGH"),
        ("payment-service", "ERROR", "Upstream gateway did not respond in time", 504, 8500, "PERFORMANCE_TIMEOUT", "MEDIUM"),
        ("api-gateway", "WARN", "No static resource /api/v1/unknown", 404, 30, "API_ERROR", "LOW"),
        ("billing-service", "ERROR", "HTTP 500 Internal Server Error during invoice save", 500, 300, "APPLICATION_EXCEPTION", "MEDIUM"),
        ("billing-service", "WARN", "HttpMessageNotReadableException: JSON parse error", 400, 25, "API_ERROR", "LOW"),
        ("notification-service", "ERROR", "External SMS provider unreachable", 503, 2100, "NETWORK_DEPENDENCY_ERROR", "HIGH"),
        ("report-service", "CRITICAL", "java.lang.OutOfMemoryError: Java heap space", 500, 15000, "MEMORY_ERROR", "CRITICAL"),
        ("core-service", "ERROR", "Unrecognized failure code X99Z", None, 180, "GENERAL_ERROR", "MEDIUM"),
    ],
)
def test_varied_error_categories(service, level, msg, http_status, latency, expected_cat, expected_sev, monkeypatch):
    monkeypatch.delenv("LLM_API_KEY", raising=False)
    res = client.post(
        "/api/ai/explain-error",
        json={
            "service_name": service,
            "log_level": level,
            "message": msg,
            "http_status": http_status,
            "response_time_ms": latency,
        },
    )
    assert res.status_code == 200
    data = res.json()
    assert data["error_category"] == expected_cat
    assert data["suggested_severity"] == expected_sev
    assert data["analysis_source"] == "FALLBACK"
    assert len(data["supporting_evidence"]) > 10
    assert len(data["severity_justification"]) > 10


def test_recurrence_escalates_severity(monkeypatch):
    monkeypatch.delenv("LLM_API_KEY", raising=False)
    res = client.post(
        "/api/ai/explain-error",
        json={
            "service_name": "billing-service",
            "log_level": "ERROR",
            "message": "HTTP 500 Internal Server Error",
            "http_status": 500,
            "occurrence_count": 12,
        },
    )
    assert res.status_code == 200
    data = res.json()
    assert data["suggested_severity"] == "HIGH"
    assert "recurrence" in data["severity_justification"].lower()


def test_malformed_request_returns_422():
    res = client.post("/api/ai/explain-error", json={"service_name": "", "log_level": "ERROR"})
    assert res.status_code == 422


def test_gemini_malformed_json_falls_back_safely(monkeypatch):
    monkeypatch.setenv("LLM_API_KEY", "dummy-key")

    class FakeResp:
        status_code = 200
        def raise_for_status(self): pass
        def json(self):
            return {"candidates": [{"content": {"parts": [{"text": "NOT VALID JSON {"}]}}]}

    monkeypatch.setattr("app.services.ai_explainer.httpx.post", lambda *a, **kw: FakeResp())
    res = client.post(
        "/api/ai/explain-error",
        json={"service_name": "auth-service", "log_level": "ERROR", "message": "HTTP 401 Unauthorized", "http_status": 401},
    )
    assert res.status_code == 200
    data = res.json()
    assert data["analysis_source"] == "FALLBACK"
    assert "fallback" in data["model_used"].lower()
    assert data["error_category"] == "AUTHENTICATION_ERROR"