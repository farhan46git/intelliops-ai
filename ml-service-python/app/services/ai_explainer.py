import json
import os
import re
import httpx
from app.schemas.ai_schema import AiExplainRequest, AiExplainResponse

DISCLAIMER = (
    "AI-generated suggestion only; verify logs and metrics before applying production fixes."
)


def _fallback_explanation(req: AiExplainRequest, reason_note: str) -> AiExplainResponse:
    msg_lower = (req.message or "").lower()
    level_upper = (req.log_level or "ERROR").upper()

    # 1. Authentication / 401 Unauthorized
    if any(k in msg_lower for k in ["invalidcredentials", "401", "unauthorized", "invalid username", "invalid password", "bad credentials"]):
        explanation = (
            f"Authentication failed in {req.service_name}: invalid username or password, "
            "or credential verification failed against the stored user hash."
        )
        steps = (
            "1. Verify the submitted username/email and password. "
            "2. Check whether the user account exists and is active in the database. "
            "3. Verify BCrypt password hashing and comparison logic. "
            "4. Inspect the authentication service and token generation logs."
        )
        category = "AUTHENTICATION_ERROR"
        severity = "LOW" if level_upper != "CRITICAL" else "MEDIUM"

    # 2. Authorization / 403 Forbidden / JWT
    elif any(k in msg_lower for k in ["403", "forbidden", "access denied", "jwt", "expired token"]):
        explanation = (
            f"Authorization failure in {req.service_name}: user lacks required role/permissions "
            "or the JWT token is expired/invalid."
        )
        steps = (
            "1. Check user role permissions (e.g., ADMIN vs USER) for this endpoint. "
            "2. Verify JWT signature secret and token expiration time. "
            "3. Inspect SecurityConfig route rules."
        )
        category = "AUTHORIZATION_ERROR"
        severity = "MEDIUM"

    # 3. Database / Connection Pool / Timeout
    elif any(k in msg_lower for k in ["timeout", "hikari", "connection pool", "timed out", "deadlock"]):
        explanation = (
            f"{req.service_name} experienced a database or downstream timeout ({req.response_time_ms}ms), "
            "likely due to connection pool exhaustion or slow queries."
        )
        steps = (
            "1. Check database connection pool active/idle counts (HikariPool). "
            "2. Inspect slow SQL queries or missing indexes. "
            "3. Verify network connectivity and timeout thresholds."
        )
        category = "DATABASE_TIMEOUT"
        severity = "CRITICAL" if level_upper == "CRITICAL" or req.response_time_ms >= 10000 else "HIGH"

    # 4. Memory / OutOfMemoryError
    elif any(k in msg_lower for k in ["outofmemory", "heap space", "oom"]):
        explanation = (
            f"{req.service_name} ran out of JVM/process memory (OOM), risking service instability or crash."
        )
        steps = (
            "1. Capture heap dump and inspect large in-memory objects. "
            "2. Check for unbounded queries (missing pagination). "
            "3. Increase container memory limits or JVM -Xmx safely."
        )
        category = "MEMORY_EXHAUSTION"
        severity = "CRITICAL"

    # 5. NullPointerException / Code Bug
    elif any(k in msg_lower for k in ["nullpointer", "null reference", "is null", "noneType".lower()]):
        explanation = (
            f"{req.service_name} encountered a null reference where a required object or value was expected."
        )
        steps = (
            "1. Check the exact class/line in the stack trace. "
            "2. Add null/empty validation before accessing object properties. "
            "3. Verify upstream request payload or database record."
        )
        category = "APPLICATION_BUG"
        severity = "MEDIUM"

    # 6. Default Fallback
    else:
        explanation = (
            f"{req.service_name} reported a {level_upper} event: {req.message} (latency {req.response_time_ms}ms)."
        )
        steps = (
            "1. Inspect full application logs around this timestamp. "
            "2. Check recent code/config deployments on this service. "
            "3. Verify dependent services and database health."
        )
        category = "GENERAL_ERROR"
        severity = "HIGH" if level_upper == "CRITICAL" else "MEDIUM"

    return AiExplainResponse(
        error_explanation=explanation,
        summary=f"[{level_upper} | {category}] {req.service_name}: {req.message[:100]}",
        suggested_steps=steps,
        error_category=category,
        suggested_severity=severity,
        analysis_source="FALLBACK",
        model_used=f"fallback-rule-suggester ({reason_note})",
        disclaimer=DISCLAIMER,
    )


def _extract_json_block(raw_text: str) -> dict:
    cleaned = raw_text.strip()
    cleaned = re.sub(r"^```(?:json)?\s*", "", cleaned)
    cleaned = re.sub(r"\s*```$", "", cleaned)
    return json.loads(cleaned)


def generate_ai_explanation(req: AiExplainRequest) -> AiExplainResponse:
    api_key = os.getenv("LLM_API_KEY", "").strip()
    if not api_key:
        return _fallback_explanation(req, "no LLM_API_KEY configured")

    model_name = os.getenv("LLM_MODEL", "gemini-3.5-flash-lite").strip()
    url = (
        f"https://generativelanguage.googleapis.com/v1beta/models/"
        f"{model_name}:generateContent?key={api_key}"
    )

    prompt = (
        "You are a senior SRE/DevOps engineer analyzing an application error log. "
        "Analyze the actual log message, exception type, HTTP status code, service name, and latency.\n"
        f"Service: {req.service_name}\n"
        f"Log Level: {req.log_level}\n"
        f"Latency: {req.response_time_ms}ms\n"
        f"Message: {req.message}\n\n"
        "Respond ONLY with valid JSON containing these exact keys:\n"
        "- error_explanation: concise 1-2 sentence root cause\n"
        "- summary: short 1-line summary\n"
        "- suggested_steps: numbered 1..4 actionable troubleshooting steps in one string\n"
        "- error_category: short uppercase tag (e.g. AUTHENTICATION_ERROR, DATABASE_TIMEOUT, MEMORY_EXHAUSTION, APPLICATION_BUG)\n"
        "- suggested_severity: strictly one of LOW, MEDIUM, HIGH, CRITICAL "
        "(use LOW/MEDIUM for client/auth errors like 401/404; HIGH/CRITICAL only for outages, OOM, or severe timeouts)"
    )

    try:
        response = httpx.post(
            url,
            json={"contents": [{"parts": [{"text": prompt}]}]},
            timeout=10.0,
        )
        response.raise_for_status()
        data = response.json()
        raw_text = data["candidates"][0]["content"]["parts"][0]["text"]
        parsed = _extract_json_block(raw_text)

        sev = str(parsed.get("suggested_severity", "MEDIUM")).upper()
        if sev not in {"LOW", "MEDIUM", "HIGH", "CRITICAL"}:
            sev = "MEDIUM"

        return AiExplainResponse(
            error_explanation=str(parsed.get("error_explanation", "")).strip() or req.message,
            summary=str(parsed.get("summary", f"[{req.log_level}] {req.service_name}")).strip(),
            suggested_steps=str(parsed.get("suggested_steps", "")).strip(),
            error_category=str(parsed.get("error_category", "GENERAL_ERROR")).upper(),
            suggested_severity=sev,
            analysis_source="GEMINI",
            model_used=model_name,
            disclaimer=DISCLAIMER,
        )
    except Exception as exc:
        return _fallback_explanation(req, f"Gemini fallback: {type(exc).__name__}")