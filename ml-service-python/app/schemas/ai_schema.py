from typing import Optional
from pydantic import BaseModel, Field


class AiExplainRequest(BaseModel):
    service_name: str = Field(..., min_length=1)
    log_level: str = Field(..., min_length=1)
    message: str = Field(..., min_length=1)
    response_time_ms: int = Field(default=0, ge=0)
    exception_name: Optional[str] = None
    http_status: Optional[int] = None
    endpoint: Optional[str] = None
    environment: Optional[str] = None
    stack_trace: Optional[str] = None
    occurrence_count: int = Field(default=1, ge=1)


class AiExplainResponse(BaseModel):
    error_explanation: str
    summary: str
    suggested_steps: str
    error_category: str = "GENERAL_ERROR"
    suggested_severity: str = "MEDIUM"
    severity_justification: str = ""
    supporting_evidence: str = ""
    contributing_factors: str = ""
    confidence_score: float = 0.75
    confidence_level: str = "MEDIUM"
    immediate_steps: str = ""
    prevention_recommendations: str = ""
    analysis_source: str = "FALLBACK"
    model_used: str
    disclaimer: str