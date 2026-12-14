from typing import Optional
from pydantic import BaseModel


class AiExplainRequest(BaseModel):
    service_name: str
    log_level: str
    message: str
    response_time_ms: int = 0
    exception_name: Optional[str] = None
    http_status: Optional[int] = None
    endpoint: Optional[str] = None
    environment: Optional[str] = None
    stack_trace: Optional[str] = None


class AiExplainResponse(BaseModel):
    error_explanation: str
    summary: str
    suggested_steps: str
    error_category: str = "GENERAL_ERROR"
    suggested_severity: str = "MEDIUM"
    supporting_evidence: str = ""
    confidence_score: float = 0.75
    immediate_steps: str = ""
    prevention_recommendations: str = ""
    analysis_source: str = "FALLBACK"
    model_used: str
    disclaimer: str