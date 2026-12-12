from pydantic import BaseModel, Field


class AiExplainRequest(BaseModel):
    service_name: str = Field(..., min_length=1)
    log_level: str = Field(..., min_length=1)
    message: str = Field(..., min_length=1)
    response_time_ms: int = Field(default=0, ge=0)


class AiExplainResponse(BaseModel):
    error_explanation: str
    summary: str
    suggested_steps: str
    model_used: str
    disclaimer: str = "AI-generated suggestion only; verify logs and metrics before applying production fixes."