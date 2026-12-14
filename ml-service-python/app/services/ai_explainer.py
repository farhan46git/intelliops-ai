import json
import logging
import os
import re
import time
import httpx
from app.schemas.ai_schema import AiExplainRequest, AiExplainResponse

logger = logging.getLogger("intelliops.ai_explainer")

DISCLAIMER = (
    "AI-generated suggestion only; verify logs and metrics before applying production fixes."
)


def _extract_json_block(raw_text: str) -> dict:
    if not raw_text or not raw_text.strip():
        raise ValueError("Empty response from Gemini")
    cleaned = raw_text.strip()
    cleaned = re.sub(r"^```(?:json)?\s*", "", cleaned)
    cleaned = re.sub(r"\s*```$", "", cleaned)
    try:
        parsed = json.loads(cleaned)
    except json.JSONDecodeError:
        match = re.search(r"\{.*\}", cleaned, re.DOTALL)
        if not match:
            raise
        parsed = json.loads(match.group(0))
    if not isinstance(parsed, dict):
        raise ValueError("Gemini JSON root must be an object")
    return parsed


def _confidence_label(score: float) -> str:
    if score >= 0.80:
        return "HIGH"
    if score >= 0.55:
        return "MEDIUM"
    return "LOW"


def _compute_severity(base_sev: str, req: AiExplainRequest, reason: str) -> tuple[str, str]:
    order = ["LOW", "MEDIUM", "HIGH", "CRITICAL"]
    idx = order.index(base_sev) if base_sev in order else 1
    notes = [reason]

    if req.occurrence_count >= 10 and idx < 3:
        idx = min(3, idx + 1)
        notes.append(f"escalated due to high recurrence ({req.occurrence_count} occurrences)")
    elif req.occurrence_count >= 5 and idx == 0:
        idx = 1
        notes.append(f"escalated from LOW due to repeated failures ({req.occurrence_count}x)")

    if (req.environment or "").upper() in {"DEV", "LOCAL", "TEST"} and idx >= 2 and req.occurrence_count < 5:
        idx -= 1
        notes.append(f"reduced in {req.environment} environment")

    if req.response_time_ms >= 10000 and idx < 3:
        idx = max(idx, 2)
        notes.append(f"severe latency ({req.response_time_ms}ms)")

    return order[idx], "; ".join(notes)


def _build_evidence(req: AiExplainRequest) -> str:
    parts = [
        f"Service={req.service_name}",
        f"Level={req.log_level.upper()}",
        f"Latency={req.response_time_ms}ms",
        f"Occurrences={req.occurrence_count}",
    ]
    if req.http_status:
        parts.append(f"HTTP={req.http_status}")
    if req.exception_name:
        parts.append(f"Exception={req.exception_name}")
    if req.endpoint:
        parts.append(f"Endpoint={req.endpoint}")
    if req.environment:
        parts.append(f"Env={req.environment}")
    parts.append(f"Message={req.message[:140]}")
    return ", ".join(parts)


def _fallback_explanation(req: AiExplainRequest, reason_note: str) -> AiExplainResponse:
    combined = " ".join(
        filter(
            None,
            [
                req.message,
                req.exception_name or "",
                str(req.http_status or ""),
                req.endpoint or "",
                req.stack_trace or "",
            ],
        )
    ).lower()
    level_upper = (req.log_level or "ERROR").upper()

    # 1. MySQL / Database Connection Refused
    if any(k in combined for k in [
        "connection refused", "sqlnontransientconnectionexception",
        "communications link failure", "could not connect to mysql",
        "cannot create poolableconnectionfactory"
    ]):
        explanation = (
            f"{req.service_name} cannot establish a TCP connection to the database server (connection refused)."
        )
        factors = "MySQL service stopped, wrong host/port in datasource URL, firewall rule, or container network mismatch."
        immediate = "1. Check if MySQL service is running. 2. Verify host and port (e.g. 3306)."
        steps = (
            "1. Check MySQL service status (Get-Service MySQL* or systemctl status mysql). "
            "2. Verify DB host, port, and spring.datasource.url. "
            "3. Test port reachability (Test-NetConnection host -Port 3306). "
            "4. Confirm database schema availability."
        )
        prevention = "Add startup health checks, connection retries, and container depends_on health conditions."
        category = "DATABASE_CONNECTION_ERROR"
        base_sev, sev_reason = "HIGH", "Database connectivity failure blocks persistence operations"
        confidence = 0.90

    # 2. Database Authentication Failure
    elif any(k in combined for k in ["access denied for user", "using password: yes", "database authentication"]):
        explanation = (
            f"{req.service_name} reached the database server, but login was rejected due to invalid DB credentials or host privileges."
        )
        factors = "Wrong DB_PASSWORD, unescaped '$' in PowerShell env vars, or missing user GRANT privileges."
        immediate = "1. Verify DB_USERNAME and DB_PASSWORD env vars."
        steps = (
            "1. Check DB_USERNAME and DB_PASSWORD values. "
            "2. Verify MySQL user grants (SHOW GRANTS FOR 'user'@'host'). "
            "3. Restart service after updating credentials."
        )
        prevention = "Use .env/secret managers and validate DB auth on startup."
        category = "DATABASE_AUTH_ERROR"
        base_sev, sev_reason = "HIGH", "Database authentication failure prevents service DB access"
        confidence = 0.90

    # 3. Authentication Failure (401)
    elif req.http_status == 401 or any(k in combined for k in [
        "invalidcredentials", "401", "unauthorized", "invalid username", "invalid password", "bad credentials"
    ]):
        explanation = (
            f"Authentication failed in {req.service_name}: submitted credentials or token were rejected (HTTP 401)."
        )
        factors = "Wrong password/username, non-existent user, or BCrypt hash mismatch."
        immediate = "1. Verify submitted credentials and check if failures come from a single IP."
        steps = (
            "1. Verify username/email and password. "
            "2. Confirm user exists and is active in the users table. "
            "3. Verify BCrypt PasswordEncoder.matches() logic. "
            "4. Check auth-service logs for repeated brute-force attempts."
        )
        prevention = "Apply login rate limiting and clear 401 audit alerts."
        category = "AUTHENTICATION_ERROR"
        base_sev, sev_reason = "LOW", "Isolated client authentication failure does not impact service availability"
        confidence = 0.90

    # 4. Authorization Failure (403)
    elif req.http_status == 403 or any(k in combined for k in ["403", "forbidden", "access denied", "expired token", "jwt"]):
        explanation = (
            f"Authorization failure in {req.service_name}: caller lacks required role/permissions or JWT is invalid/expired (HTTP 403)."
        )
        factors = "Missing ADMIN/USER role, expired JWT token, or mismatched JWT_SECRET."
        immediate = "1. Inspect user role and Bearer token expiry."
        steps = (
            "1. Check user role claims in JWT and database. "
            "2. Verify JWT_SECRET consistency and expiration config. "
            "3. Review SecurityConfig endpoint authorization rules."
        )
        prevention = "Standardize RBAC role checks and token refresh handling."
        category = "AUTHORIZATION_ERROR"
        base_sev, sev_reason = "MEDIUM", "Access denied for specific caller; core service remains up"
        confidence = 0.86

    # 5. Memory Exhaustion (OOM)
    elif any(k in combined for k in ["outofmemory", "heap space", "oom"]):
        explanation = f"{req.service_name} exhausted available heap memory (OutOfMemoryError)."
        factors = "Unbounded findAll() queries, memory leaks, or undersized JVM -Xmx limit."
        immediate = "1. Capture heap dump and restart affected instance if unresponsive."
        steps = (
            "1. Inspect heap dump to locate large retained objects. "
            "2. Replace unbounded findAll() calls with Pageable SQL queries. "
            "3. Adjust JVM -Xmx and container memory limits."
        )
        prevention = "Enforce pagination and heap usage alerts."
        category = "MEMORY_ERROR"
        base_sev, sev_reason = "CRITICAL", "Memory exhaustion causes imminent service crash"
        confidence = 0.92

    # 6. NullPointerException / Java Exception
    elif any(k in combined for k in ["nullpointerexception", "nullpointer", "cannot invoke", "is null"]):
        explanation = (
            f"{req.service_name} threw a NullPointerException while accessing an uninitialized or null reference."
        )
        factors = "Missing DTO validation, null DB lookup result, or unexpected upstream payload."
        immediate = "1. Inspect the exact class and line number in the stack trace."
        steps = (
            "1. Locate the failing line in the stack trace. "
            "2. Add null checks, Optional<T> handling, or @NotNull validation. "
            "3. Add a unit test covering the null input case."
        )
        prevention = "Enforce @Valid DTO validation and defensive null checks."
        category = "APPLICATION_EXCEPTION"
        base_sev, sev_reason = "MEDIUM", "Single request failed due to code bug; service still running"
        confidence = 0.87

    # 7. HTTP 504 Gateway Timeout / Timeout / Slow API
    elif req.http_status == 504 or any(k in combined for k in [
        "504", "gateway timeout", "timeout", "timed out", "hikari", "sockettimeout"
    ]) or req.response_time_ms >= 5000:
        explanation = (
            f"{req.service_name} experienced a timeout or high latency ({req.response_time_ms}ms) waiting on a dependency."
        )
        factors = "Slow SQL queries, exhausted HikariPool connections, or slow external API."
        immediate = "1. Check downstream health and DB active connection count."
        steps = (
            "1. Inspect downstream dependency latency and health endpoints. "
            "2. Check HikariPool usage and slow SQL queries. "
            "3. Tune connect/read timeouts and add async processing."
        )
        prevention = "Use non-blocking workers, timeouts, and circuit breakers."
        category = "PERFORMANCE_TIMEOUT"
        base_sev, sev_reason = "MEDIUM", "Latency degradation detected; impact depends on recurrence"
        confidence = 0.85

    # 8. HTTP 502 Bad Gateway
    elif req.http_status == 502 or any(k in combined for k in ["502", "bad gateway", "invalid response from upstream"]):
        explanation = (
            f"{req.service_name} received an invalid or malformed response from an upstream server (HTTP 502 Bad Gateway)."
        )
        factors = "Upstream process crashed mid-request, reverse proxy misconfiguration, or protocol mismatch."
        immediate = "1. Check upstream service logs and proxy/gateway configuration."
        steps = (
            "1. Verify upstream service health and recent restarts. "
            "2. Check reverse proxy / Nginx / API Gateway upstream URL and port. "
            "3. Inspect payload size or protocol headers."
        )
        prevention = "Configure upstream health probes and graceful restarts."
        category = "NETWORK_DEPENDENCY_ERROR"
        base_sev, sev_reason = "HIGH", "Upstream gateway failure disrupts dependent requests"
        confidence = 0.85

    # 9. HTTP 503 / External Service / Network Connection Failure
    elif req.http_status == 503 or any(k in combined for k in [
        "503", "service unavailable", "connectexception", "unknownhost", "network", "dns", "unreachable"
    ]):
        explanation = (
            f"{req.service_name} could not reach an external/downstream service or dependency (HTTP 503 / network failure)."
        )
        factors = "Target service down, DNS resolution failure, wrong base URL, or firewall block."
        immediate = "1. Check downstream /health endpoint and target host/port."
        steps = (
            "1. Verify the target service is running and reachable. "
            "2. Check DNS resolution and service base URL env vars. "
            "3. Confirm retry/fallback logic handles transient outages."
        )
        prevention = "Implement circuit breakers, health checks, and retries with backoff."
        category = "NETWORK_DEPENDENCY_ERROR"
        base_sev, sev_reason = "HIGH", "External/downstream dependency unavailable"
        confidence = 0.85

    # 10. HTTP 404 Not Found
    elif req.http_status == 404 or any(k in combined for k in ["404", "not found", "nohandlerfound", "no static resource"]):
        explanation = (
            f"{req.service_name} returned HTTP 404 Not Found because the requested route or resource ID does not exist."
        )
        factors = "Typo in endpoint URL, wrong HTTP method, or deleted/missing record ID."
        immediate = "1. Verify the exact URL path, HTTP method, and resource ID."
        steps = (
            "1. Check controller @RequestMapping path and HTTP method. "
            "2. Confirm whether the requested ID exists in the database. "
            "3. Check frontend/client API base path."
        )
        prevention = "Maintain API contract tests and clear 404 error responses."
        category = "API_ERROR"
        base_sev, sev_reason = "LOW", "Client requested missing resource; service unaffected"
        confidence = 0.86

    # 11. HTTP 400 Bad Request / Malformed Input
    elif req.http_status == 400 or any(k in combined for k in ["400", "bad request", "httpmessagenotreadable", "validation failed", "malformed"]):
        explanation = (
            f"{req.service_name} rejected an invalid or malformed client request (HTTP 400 Bad Request)."
        )
        factors = "Invalid JSON syntax, missing required fields, or wrong data types."
        immediate = "1. Inspect the incoming request payload and validation error message."
        steps = (
            "1. Validate JSON syntax and required DTO fields. "
            "2. Confirm Content-Type: application/json header is present. "
            "3. Check Bean Validation annotations on the request DTO."
        )
        prevention = "Enforce schema validation on both client and server."
        category = "API_ERROR"
        base_sev, sev_reason = "LOW", "Single malformed client request rejected safely"
        confidence = 0.88

    # 12. HTTP 500 Internal Server Error
    elif req.http_status == 500 or any(k in combined for k in ["500", "internal server error"]):
        explanation = (
            f"{req.service_name} encountered an unhandled internal server error (HTTP 500)."
        )
        factors = "Unhandled runtime exception, unexpected state, or downstream failure."
        immediate = "1. Locate the exact exception and stack trace for this request."
        steps = (
            "1. Search application logs for the stack trace around this timestamp. "
            "2. Check GlobalExceptionHandler and recent code changes. "
            "3. Add defensive handling and an automated regression test."
        )
        prevention = "Add global exception handlers and integration tests for edge cases."
        category = "APPLICATION_EXCEPTION"
        base_sev, sev_reason = "MEDIUM", "Single HTTP 500 without evidence of widespread outage"
        confidence = 0.72

    # 13. Unknown / General / Incomplete Log
    else:
        explanation = (
            f"Probable issue in {req.service_name}: '{req.message[:100]}'. "
            "Log lacks specific exception/HTTP/stack-trace details to confirm a definitive root cause."
        )
        factors = "Possible unhandled exception, configuration mismatch, or transient dependency issue (missing stack trace)."
        immediate = "1. Collect full stack trace, exception name, and HTTP status for this event."
        steps = (
            "1. Inspect raw service logs around this timestamp. "
            "2. Include exceptionName, httpStatus, and stackTrace in future log payloads. "
            "3. Check recent deployments and dependency health."
        )
        prevention = "Standardize structured logging with exception and correlation IDs."
        category = "GENERAL_ERROR"
        base_sev, sev_reason = ("HIGH" if level_upper == "CRITICAL" else "MEDIUM"), "Insufficient log context; default conservative severity"
        confidence = 0.45

    final_sev, final_reason = _compute_severity(base_sev, req, sev_reason)

    return AiExplainResponse(
        error_explanation=explanation,
        summary=f"[{level_upper} | {category}] {req.service_name}: {req.message[:100]}",
        suggested_steps=steps,
        error_category=category,
        suggested_severity=final_sev,
        severity_justification=final_reason,
        supporting_evidence=_build_evidence(req),
        contributing_factors=factors,
        confidence_score=confidence,
        confidence_level=_confidence_label(confidence),
        immediate_steps=immediate,
        prevention_recommendations=prevention,
        analysis_source="FALLBACK",
        model_used=f"fallback-rule-suggester ({reason_note})",
        disclaimer=DISCLAIMER,
    )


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
        "You are a senior SRE/DevOps engineer performing root cause analysis.\n"
        "STRICT RULES:\n"
        "1. Analyze ONLY the evidence provided. NEVER invent facts not in the log.\n"
        "2. Distinguish confirmed evidence from possible contributing factors.\n"
        "3. Do NOT blame passwords when evidence shows Connection refused.\n"
        "4. Determine severity using impact, error type, environment, latency, and occurrence_count (do NOT mark every 500 or DB error HIGH blindly).\n\n"
        f"Service: {req.service_name}\n"
        f"Environment: {req.environment or 'unknown'}\n"
        f"Log Level: {req.log_level}\n"
        f"Occurrences: {req.occurrence_count}\n"
        f"Exception: {req.exception_name or 'N/A'}\n"
        f"HTTP Status: {req.http_status or 'N/A'}\n"
        f"Endpoint: {req.endpoint or 'N/A'}\n"
        f"Latency: {req.response_time_ms}ms\n"
        f"Message: {req.message}\n"
        f"Stack Trace: {(req.stack_trace or 'N/A')[:1500]}\n\n"
        "Return a valid JSON object with these exact keys:\n"
        "- error_explanation: concise root cause grounded in evidence\n"
        "- summary: 1-line summary\n"
        "- supporting_evidence: exact clues present in the log\n"
        "- contributing_factors: possible contributing factors (clearly framed as possibilities)\n"
        "- immediate_steps: 1-2 immediate triage steps\n"
        "- suggested_steps: numbered 1..4 specific troubleshooting steps\n"
        "- prevention_recommendations: 1-2 prevention recommendations\n"
        "- confidence_score: float between 0.0 and 1.0\n"
        "- error_category: short uppercase category (e.g. AUTHENTICATION_ERROR, DATABASE_CONNECTION_ERROR, DATABASE_AUTH_ERROR, API_ERROR, APPLICATION_EXCEPTION, NETWORK_DEPENDENCY_ERROR, PERFORMANCE_TIMEOUT, MEMORY_ERROR, GENERAL_ERROR)\n"
        "- suggested_severity: strictly one of LOW, MEDIUM, HIGH, CRITICAL\n"
        "- severity_justification: 1-sentence reason for the chosen severity"
    )

    payload = {
        "contents": [{"parts": [{"text": prompt}]}],
        "generationConfig": {
            "responseMimeType": "application/json",
            "temperature": 0.2,
        },
    }

    last_error = "UnknownError"
    for attempt in range(3):
        try:
            response = httpx.post(url, json=payload, timeout=12.0)
            if response.status_code in (429, 503) and attempt < 2:
                last_error = f"HTTP_{response.status_code}"
                logger.warning("Gemini transient %s on attempt %d", response.status_code, attempt + 1)
                time.sleep(1.0 * (attempt + 1))
                continue
            response.raise_for_status()
            data = response.json()
            candidates = data.get("candidates") or []
            if not candidates:
                raise ValueError("No candidates in Gemini response")
            raw_text = candidates[0]["content"]["parts"][0]["text"]
            parsed = _extract_json_block(raw_text)

            sev = str(parsed.get("suggested_severity", "MEDIUM")).upper()
            if sev not in {"LOW", "MEDIUM", "HIGH", "CRITICAL"}:
                sev = "MEDIUM"

            conf = float(parsed.get("confidence_score", 0.8))
            conf = max(0.0, min(1.0, conf))

            explanation = str(parsed.get("error_explanation", "")).strip()
            steps = str(parsed.get("suggested_steps", "")).strip()
            if not explanation or not steps:
                raise ValueError("Incomplete JSON fields from Gemini")

            return AiExplainResponse(
                error_explanation=explanation,
                summary=str(parsed.get("summary", f"[{req.log_level}] {req.service_name}")).strip(),
                suggested_steps=steps,
                error_category=str(parsed.get("error_category", "GENERAL_ERROR")).upper(),
                suggested_severity=sev,
                severity_justification=str(parsed.get("severity_justification", "")).strip(),
                supporting_evidence=str(parsed.get("supporting_evidence", _build_evidence(req))).strip(),
                contributing_factors=str(parsed.get("contributing_factors", "")).strip(),
                confidence_score=conf,
                confidence_level=_confidence_label(conf),
                immediate_steps=str(parsed.get("immediate_steps", "")).strip(),
                prevention_recommendations=str(parsed.get("prevention_recommendations", "")).strip(),
                analysis_source="GEMINI",
                model_used=model_name,
                disclaimer=DISCLAIMER,
            )
        except Exception as exc:
            last_error = type(exc).__name__
            logger.warning("Gemini attempt %d failed: %s", attempt + 1, last_error)
            if attempt < 2:
                time.sleep(0.8 * (attempt + 1))

    return _fallback_explanation(req, f"Gemini fallback: {last_error}")