from fastapi.testclient import TestClient
from app.main import app
from app.services.time_window_detector import window_tracker

client = TestClient(app)


def setup_function():
    window_tracker.reset()


def test_ml_warming_up_status_when_insufficient_history():
    payload = {
        "service_name": "billing-service",
        "log_level": "INFO",
        "message": "Invoice fetched",
        "response_time_ms": 80,
    }
    res = client.post("/api/ml/analyze-log", json=payload)
    assert res.status_code == 200
    data = res.json()
    assert data["is_anomaly"] is False
    assert data["baseline_status"].startswith("WARMING_UP")


def test_ml_detects_latency_spike_against_service_baseline():
    for _ in range(5):
        client.post(
            "/api/ml/analyze-log",
            json={
                "service_name": "catalog-service",
                "log_level": "INFO",
                "message": "Fetched product list",
                "response_time_ms": 95,
            },
        )

    spike_res = client.post(
        "/api/ml/analyze-log",
        json={
            "service_name": "catalog-service",
            "log_level": "INFO",
            "message": "Fetched product list",
            "response_time_ms": 2200,
        },
    )
    assert spike_res.status_code == 200
    data = spike_res.json()
    assert data["baseline_status"] == "READY"
    assert data["is_anomaly"] is True
    assert any("Latency spike" in sig for sig in data["detection_signals"])


def test_ml_detects_error_rate_burst():
    for i in range(5):
        res = client.post(
            "/api/ml/analyze-log",
            json={
                "service_name": "checkout-service",
                "log_level": "ERROR",
                "message": f"Gateway timeout attempt {i}",
                "response_time_ms": 600,
            },
        )
    data = res.json()
    assert res.status_code == 200
    assert data["is_anomaly"] is True
    assert data["window_error_rate"] >= 0.5
    assert any("Error-rate burst" in sig for sig in data["detection_signals"])
    