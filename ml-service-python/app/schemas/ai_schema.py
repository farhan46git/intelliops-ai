from pydantic import BaseModel


class AiExplainRequest(BaseModel):
    service_name: str
    log_level: str
    message: str
    response_time_ms: int = 0


class AiExplainResponse(BaseModel):
    error_explanation: str
    summary: str
    suggested_steps: str
    error_category: str = "GENERAL_ERROR"
    suggested_severity: str = "MEDIUM"
    analysis_source: str = "FALLBACK"
    model_used: str
    disclaimer: str