import json
import os
import httpx
from app.schemas.ai_schema import AiExplainRequest, AiExplainResponse


def _fallback_explanation(req: AiExplainRequest, reason: str) -> AiExplainResponse:
    msg_lower = req.message.lower()

    if "timeout" in msg_lower or "hikari" in msg_lower or "pool" in msg_lower:
        explanation = (
            f"Suggested cause: {req.service_name} experienced a connection or response timeout "
            f"({req.response_time_ms}ms), possibly due to database pool exhaustion or slow downstream dependency."
        )
        steps = (
            "1. Check database connection pool active/idle counts. "
            "2. Inspect slow SQL queries or downstream service latency. "
            "3. Verify network connectivity and timeout configurations."
        )
    elif "outofmemory" in msg_lower or "heap" in msg_lower:
        explanation = (
            f"Suggested cause: {req.service_name} likely ran out of JVM heap memory "
            "during heavy processing or due to a memory leak."
        )
        steps = (
            "1. Inspect recent heap dump or GC logs. "
            "2. Check for large unclosed collections or batch sizes. "
            "3. Review JVM -Xmx memory limits."
        )
    elif "nullpointer" in msg_lower or "null" in msg_lower:
        explanation = (
            f"Suggested cause: {req.service_name} encountered a null reference where an object or token was expected."
        )
        steps = (
            "1. Check the exact stack trace line mentioned in the log. "
            "2. Add null/empty validation before accessing the object. "
            "3. Verify upstream payload or token generation."
        )
    else:
        explanation = (
            f"Suggested cause: {req.service_name} logged a {req.log_level} event "
            f"with latency {req.response_time_ms}ms."
        )
        steps = (
            "1. Review surrounding logs for the same service and timestamp. "
            "2. Check service CPU, memory, and dependency health. "
            "3. Reproduce the failing request in a staging environment."
        )

    return AiExplainResponse(
        error_explanation=explanation,
        summary=f"[{req.log_level}] Potential issue in {req.service_name}: {req.message[:100]}",
        suggested_steps=steps,
        model_used=f"fallback-rule-suggester ({reason})",
    )


def generate_ai_explanation(req: AiExplainRequest) -> AiExplainResponse:
    api_key = os.getenv("LLM_API_KEY", "").strip()
    if not api_key:
        return _fallback_explanation(req, "no LLM_API_KEY configured")

    model_name = os.getenv("LLM_MODEL", "gemini-2.0-flash").strip()
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model_name}:generateContent?key={api_key}"

    prompt = (
        "You are a senior SRE assistant. Treat your answer strictly as a suggestion, not a confirmed root cause.\n"
        f"Service: {req.service_name}\n"
        f"Log Level: {req.log_level}\n"
        f"Response Time: {req.response_time_ms} ms\n"
        f"Log Message: {req.message}\n\n"
        "Respond ONLY with valid JSON having exact keys: "
        '"error_explanation", "summary", "suggested_steps". Keep each concise and actionable.'
    )

    payload = {"contents": [{"parts": [{"text": prompt}]}]}

    try:
        with httpx.Client(timeout=8.0) as client:
            resp = client.post(url, json=payload)
            resp.raise_for_status()
            data = resp.json()

        raw_text = data["candidates"][0]["content"]["parts"][0]["text"].strip()
        # Strip markdown code fences if LLM wraps JSON in ```json ... ```
        if raw_text.startswith("```"):
            raw_text = raw_text.strip("`").removeprefix("json").strip()

        parsed = json.loads(raw_text)
        return AiExplainResponse(
            error_explanation=parsed.get("error_explanation", "No explanation returned."),
            summary=parsed.get("summary", f"{req.log_level} in {req.service_name}"),
            suggested_steps=parsed.get("suggested_steps", "Check service logs and metrics."),
            model_used=model_name,
        )
    except Exception:
        return _fallback_explanation(req, "LLM API unavailable or invalid response")