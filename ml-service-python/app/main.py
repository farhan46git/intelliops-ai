from fastapi import FastAPI
from app.schemas.log_schema import LogAnalyzeRequest, LogAnalyzeResponse

app = FastAPI(
    title="IntelliOps AI - ML & AI Microservice",
    description="Handles log anomaly detection and AI error explanations",
    version="1.0.0"
)


@app.get("/health")
def health_check():
    return {"status": "UP", "service": "ml-service-python"}


@app.post("/api/ml/analyze-log", response_model=LogAnalyzeResponse)
def analyze_log(request: LogAnalyzeRequest):
    level = request.log_level.strip().upper()

    # Module 6 baseline check (Module 7 mein iski jagah trained Isolation Forest model aayega)
    is_anomaly = level in ("ERROR", "CRITICAL") or request.response_time_ms >= 3000
    score = -0.75 if is_anomaly else 0.20
    reason = (
        f"High severity ({level}) or high latency ({request.response_time_ms}ms) detected"
        if is_anomaly
        else "Normal log behavior"
    )

    return LogAnalyzeResponse(
        service_name=request.service_name,
        log_level=level,
        is_anomaly=is_anomaly,
        anomaly_score=score,
        model_version="baseline-rule-v0",
        reason=reason,
    )