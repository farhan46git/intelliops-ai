from pydantic import BaseModel, Field


class LogAnalyzeRequest(BaseModel):
    service_name: str = Field(..., min_length=1, description="Name of the monitored service")
    log_level: str = Field(..., min_length=1, description="INFO, WARN, ERROR, or CRITICAL")
    message: str = Field(..., min_length=1, description="Raw log message")
    response_time_ms: int = Field(default=0, ge=0, description="Response time in milliseconds")


class LogAnalyzeResponse(BaseModel):
    service_name: str
    log_level: str
    is_anomaly: bool
    anomaly_score: float
    model_version: str
    reason: str