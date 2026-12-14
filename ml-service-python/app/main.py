from pathlib import Path
import joblib
import numpy as np
from fastapi import FastAPI, HTTPException

from app.schemas.ai_schema import AiExplainRequest, AiExplainResponse
from app.schemas.log_schema import LogAnalyzeRequest, LogAnalyzeResponse
from app.services.ai_explainer import generate_ai_explanation
from app.services.feature_extractor import extract_features
from app.services.time_window_detector import window_tracker

app = FastAPI(
    title="IntelliOps AI - ML & AI Microservice",
    description="Handles log anomaly detection and AI error explanations",
    version="1.1.0",
)

MODEL_PATH = Path(__file__).resolve().parent / "models" / "isolation_forest.joblib"
ml_model = None
if MODEL_PATH.exists():
    ml_model = joblib.load(MODEL_PATH)


@app.get("/health")
def health_check():
    return {
        "status": "UP",
        "service": "ml-service-python",
        "model_loaded": ml_model is not None,
    }


@app.post("/api/ml/analyze-log", response_model=LogAnalyzeResponse)
def analyze_log(request: LogAnalyzeRequest):
    if ml_model is None:
        raise HTTPException(
            status_code=503,
            detail="ML model not loaded. Run train_model.py first.",
        )

    level = request.log_level.strip().upper()
    features = extract_features(level, request.message, request.response_time_ms)
    X = np.array([features], dtype=np.float64)

    score = float(ml_model.decision_function(X)[0])
    pred = int(ml_model.predict(X)[0])
    iforest_anomaly = pred == 1

    window_eval = window_tracker.evaluate_and_record(
        service_name=request.service_name,
        log_level=level,
        response_time_ms=request.response_time_ms,
    )

    signals = list(window_eval.signals)
    if iforest_anomaly:
        signals.insert(
            0,
            f"Isolation Forest flagged anomaly (score={round(score, 4)}, severity={level}, latency={request.response_time_ms}ms)",
        )

    is_anomaly = iforest_anomaly or window_eval.latency_spike or window_eval.error_rate_spike

    if is_anomaly:
        reason = " | ".join(signals)
    else:
        reason = f"Normal log pattern (score={round(score, 4)}, baseline={window_eval.baseline_status})"

    return LogAnalyzeResponse(
        service_name=request.service_name,
        log_level=level,
        is_anomaly=is_anomaly,
        anomaly_score=score,
        model_version=ml_model.model_version,
        reason=reason,
        baseline_status=window_eval.baseline_status,
        window_event_count=window_eval.window_event_count,
        window_error_rate=window_eval.window_error_rate,
        detection_signals=signals,
    )


@app.post("/api/ai/explain-error", response_model=AiExplainResponse)
def explain_error(request: AiExplainRequest):
    return generate_ai_explanation(request)