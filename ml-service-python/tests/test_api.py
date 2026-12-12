from fastapi.testclient import TestClient
from app.main import app

client = TestClient(app)


def test_health_endpoint():
    response = client.get("/health")
    assert response.status_code == 200
    data = response.json()
    assert "status" in data


def test_ml_analyze_normal_log():
    payload = {
        "service_name": "auth-service",
        "log_level": "INFO",
        "message": "User login succeeded",
        "response_time_ms": 45
    }
    response = client.post("/api/ml/analyze-log", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert data["is_anomaly"] is False
    assert "anomaly_score" in data
    assert data["model_version"] == "isolation-forest-v1"


def test_ml_analyze_anomalous_log():
    payload = {
        "service_name": "payment-service",
        "log_level": "CRITICAL",
        "message": "OutOfMemoryError timeout exception failed fatal",
        "response_time_ms": 14500
    }
    response = client.post("/api/ml/analyze-log", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert data["is_anomaly"] is True
    assert data["anomaly_score"] < 0


def test_ai_explain_error():
    payload = {
        "service_name": "payment-service",
        "log_level": "CRITICAL",
        "message": "Database connection pool exhausted: HikariPool timeout",
        "response_time_ms": 15000
    }
    response = client.post("/api/ai/explain-error", json=payload)
    assert response.status_code == 200
    data = response.json()
    assert "error_explanation" in data
    assert "suggested_steps" in data
    assert "disclaimer" in data