from typing import List, Optional
from pydantic import BaseModel, Field


class LogAnalyzeRequest(BaseModel):
    service_name: str = Field(..., min_length=1, description="Name of the monitored service")
    log_level: str = Field(..., min_length=1, description="INFO, WARN, ERROR, CRITICAL")
    message: str = Field(..., min_length=1, description="Raw log message")
    response_time_ms: int = Field(0, ge=0, description="Request response time in milliseconds")


class LogAnalyzeResponse(BaseModel):
    service_name: str
    log_level: str
    is_anomaly: bool
    anomaly_score: float
    model_version: str
    reason: str
    baseline_status: Optional[str] = None
    window_event_count: int = 1
    window_error_rate: float = 0.0
    detection_signals: List[str] = Field(default_factory=list)