import json
import os
import re
import time
import httpx
from app.schemas.ai_schema import AiExplainRequest, AiExplainResponse

DISCLAIMER = (
    "AI-generated suggestion only; verify logs and metrics before applying production fixes."
)


def _extract_json_block(raw_text: str) -> dict:
    cleaned = raw_text.strip()
    cleaned = re.sub(r"^```(?:json)?\s*", "", cleaned)
    cleaned = re.sub(r"\s*```$", "", cleaned)
    try:
        return json.loads(cleaned)
    except json.JSONDecodeError:
        match = re.search(r"\{.*\}", cleaned, re.DOTALL)
        if match:
            return json.loads(match.group(0))
        raise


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

    # 1. MySQL / Database Connection Refused (503)
    if any(k in combined for k in ["connection refused", "sqlnontransientconnectionexception", "communications link failure", "could not connect to mysql", "cannot create poolableconnectionfactory"]):
        explanation = (
            f"{req.service_name} cannot establish a TCP connection to the MySQL server "
            "(connection refused at target host/port). The MySQL service may be stopped, unreachable, or listening on a different port."
        )
        immediate = "1. Check if the MySQL service (e.g., MySQL97 / mysqld) is running. 2. Verify host and port (e.g., 127.0.0.1:3306)."
        steps = (
            "1. Check MySQL service status (Get-Service MySQL* or systemctl status mysql). "
            "2. Verify configured DB host, port 3306, and spring.datasource.url. "
            "3. Test port reachability (Test-NetConnection 127.0.0.1 -Port 3306) and firewall/Docker network rules. "
            "4. Confirm the target database schema exists and accepts connections."
        )
        prevention = "Configure health checks, connection retries, and container depends_on health conditions."
        category = "DATABASE_ERROR"
        severity = "CRITICAL"
        confidence = 0.92

    # 2. Database Authentication Failure
    elif any(k in combined for k in ["access denied for user", "using password: yes", "database authentication"]):
        explanation = (
            f"{req.service_name} reached the database server, but authentication failed due to invalid DB username, password, or host privileges."
        )
        immediate = "1. Verify DB_PASSWORD environment variable. 2. Check MySQL user grants."
        steps = (
            "1. Verify DB_USERNAME and DB_PASSWORD environment variables (watch for PowerShell $ escaping). "
            "2. Confirm MySQL user privileges (SHOW GRANTS FOR 'user'@'localhost'). "
            "3. Restart the application after updating credentials."
        )
        prevention = "Manage DB credentials via secure secrets/env files and validate on startup."
        category = "DATABASE_ERROR"
        severity = "HIGH"
        confidence = 0.90

    # 3. Authentication Failure (401)
    elif any(k in combined for k in ["invalidcredentials", "401", "unauthorized", "invalid username", "invalid password", "bad credentials"]):
        explanation = (
            f"Authentication failed in {req.service_name}: invalid username/email or password, "
            "or credential verification failed against the stored password hash."
        )
        immediate = "1. Confirm credentials being submitted. 2. Check if repeated 401s come from one IP."
        steps = (
            "1. Verify the submitted username/email and password. "
            "2. Check whether the user exists and is active in the users table. "
            "3. Verify BCrypt password hashing and PasswordEncoder.matches() comparison. "
            "4. Inspect auth-service login endpoint logs for brute-force attempts."
        )
        prevention = "Add rate limiting on /api/auth/login and clear validation feedback."
        category = "AUTHENTICATION_ERROR"
        severity = "LOW"
        confidence = 0.92

    # 4. Authorization Failure (403)
    elif any(k in combined for k in ["403", "forbidden", "access denied", "expired token", "jwt"]):
        explanation = (
            f"Authorization failure in {req.service_name}: user lacks required role permissions or JWT token is invalid/expired."
        )
        immediate = "1. Check Authorization Bearer token expiry. 2. Verify user role."
        steps = (
            "1. Verify user role (ADMIN vs USER) in database and JWT claims. "
            "2. Check JWT_SECRET consistency and token expiration time. "
            "3. Inspect SecurityConfig route authorization rules."
        )
        prevention = "Implement clear 401/403 error responses and token refresh workflows."
        category = "AUTHORIZATION_ERROR"
        severity = "MEDIUM"
        confidence = 0.88

    # 5. Memory Exhaustion (OOM)
    elif any(k in combined for k in ["outofmemory", "heap space", "oom"]):
        explanation = f"{req.service_name} exhausted available JVM/process heap memory (OutOfMemoryError)."
        immediate = "1. Restart affected instance to restore traffic. 2. Capture heap dump."
        steps = (
            "1. Analyze heap dump (jmap/VisualVM) to find leaking objects. "
            "2. Replace unbounded findAll() queries with paginated SQL queries. "
            "3. Tune JVM -Xmx limits and container memory."
        )
        prevention = "Enforce pagination on all list endpoints and monitor heap usage."
        category = "MEMORY_ERROR"
        severity = "CRITICAL"
        confidence = 0.93

    # 6. NullPointerException (Java / Application Bug)
    elif any(k in combined for k in ["nullpointerexception", "nullpointer", "cannot invoke", "because \"", "is null"]):
        explanation = (
            f"{req.service_name} threw a NullPointerException while dereferencing an uninitialized or missing object."
        )
        immediate = "1. Check the exact class and line number in the stack trace."
        steps = (
            "1. Inspect the failing method and line number in the stack trace. "
            "2. Add null checks, Optional handling, or @NotNull DTO validation. "
            "3. Verify upstream service or database returned expected non-null data."
        )
        prevention = "Use Bean Validation (@Valid) and Optional<T> for nullable lookups."
        category = "APPLICATION_EXCEPTION"
        severity = "HIGH" if level_upper == "CRITICAL" else "MEDIUM"
        confidence = 0.88

    # 7. Timeout / Slow API Response
    elif any(k in combined for k in ["timeout", "timed out", "hikari", "sockettimeout", "read timed out"]) or req.response_time_ms >= 5000:
        explanation = (
            f"{req.service_name} experienced a timeout or severe latency ({req.response_time_ms}ms) waiting on a database or downstream API."
        )
        immediate = "1. Check downstream service health and DB connection pool."
        steps = (
            "1. Inspect downstream dependency latency and health endpoints. "
            "2. Check HikariPool active/pending connections and slow SQL queries. "
            "3. Verify connect/read timeout values and retry policies."
        )
        prevention = "Use async processing, timeouts, and circuit breakers for external calls."
        category = "PERFORMANCE_TIMEOUT"
        severity = "CRITICAL" if req.response_time_ms >= 10000 or level_upper == "CRITICAL" else "HIGH"
        confidence = 0.87

    # 8. HTTP 404 Not Found
    elif any(k in combined for k in ["404", "not found", "nohandlerfound", "no static resource"]):
        explanation = (
            f"{req.service_name} returned HTTP 404 Not Found — requested endpoint path or resource ID does not exist."
        )
        immediate = "1. Verify the exact request URL, HTTP method, and resource ID."
        steps = (
            "1. Check controller @RequestMapping path and HTTP method (GET/POST/PUT). "
            "2. Verify if the requested record ID exists in the database. "
            "3. Check API versioning or frontend base URL."
        )
        prevention = "Add API contract tests and clear 404 error payloads."
        category = "API_ERROR"
        severity = "LOW"
        confidence = 0.86

    # 9. HTTP 400 Bad Request / Malformed Input
    elif any(k in combined for k in ["400", "bad request", "httpmessagenotreadable", "validation failed", "malformed"]):
        explanation = (
            f"{req.service_name} rejected a client request (HTTP 400) due to malformed JSON or failed payload validation."
        )
        immediate = "1. Inspect the incoming JSON payload and validation error field."
        steps = (
            "1. Verify JSON syntax, data types, and required fields in the client request. "
            "2. Check @Valid DTO constraints on the endpoint. "
            "3. Ensure Content-Type: application/json header is set."
        )
        prevention = "Document API schemas clearly and validate inputs at client & server."
        category = "API_ERROR"
        severity = "LOW"
        confidence = 0.88

    # 10. External Service / Network Connection Failure (503 / 502 / ConnectException)
    elif any(k in combined for k in ["503", "502", "service unavailable", "connectexception", "unknownhost", "name resolution", "network"]):
        explanation = (
            f"{req.service_name} failed to reach an external or downstream dependency (503/network failure)."
        )
        immediate = "1. Check target service health endpoint and DNS/host configuration."
        steps = (
            "1. Verify the downstream service is running and listening on the expected port. "
            "2. Check DNS resolution, base URL environment variables, and firewall rules. "
            "3. Inspect retry/fallback handling for transient outages."
        )
        prevention = "Implement health probes, controlled retries with backoff, and circuit breakers."
        category = "NETWORK_DEPENDENCY_ERROR"
        severity = "HIGH"
        confidence = 0.85

    # 11. HTTP 500 Internal Server Error
    elif any(k in combined for k in ["500", "internal server error"]):
        explanation = (
            f"{req.service_name} returned HTTP 500 Internal Server Error due to an unhandled server-side exception."
        )
        immediate = "1. Inspect server logs and stack trace around this requestId/timestamp."
        steps = (
            "1. Locate the unhandled exception in backend logs. "
            "2. Check GlobalExceptionHandler mappings and recent code changes. "
            "3. Reproduce the failing request in a test case."
        )
        prevention = "Handle expected exceptions cleanly and add automated integration tests."
        category = "APPLICATION_EXCEPTION"
        severity = "HIGH"
        confidence = 0.80

    # 12. Unknown / General Exception
    else:
        explanation = (
            f"Probable server-side issue in {req.service_name}: {req.message} (latency {req.response_time_ms}ms). "
            "Additional stack trace or HTTP context is recommended for a definitive root cause."
        )
        immediate = "1. Capture full stack trace and request context around this timestamp."
        steps = (
            "1. Inspect full application logs and stack trace for this service. "
            "2. Check recent deployments or configuration changes. "
            "3. Verify database and downstream service health."
        )
        prevention = "Include exceptionName, httpStatus, and stackTrace in log payloads."
        category = "GENERAL_ERROR"
        severity = "HIGH" if level_upper == "CRITICAL" else "MEDIUM"
        confidence = 0.55

    return AiExplainResponse(
        error_explanation=explanation,
        summary=f"[{level_upper} | {category}] {req.service_name}: {req.message[:110]}",
        suggested_steps=steps,
        error_category=category,
        suggested_severity=severity,
        supporting_evidence=f"Service={req.service_name}, Level={level_upper}, Latency={req.response_time_ms}ms, Message={req.message[:120]}",
        confidence_score=confidence,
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
        "You are a senior SRE/DevOps engineer performing root cause analysis on a real application log.\n"
        "Analyze ONLY the actual evidence provided below. Never invent facts or blame passwords when evidence shows Connection refused.\n"
        f"Service: {req.service_name}\n"
        f"Environment: {req.environment or 'unknown'}\n"
        f"Log Level: {req.log_level}\n"
        f"Exception: {req.exception_name or 'N/A'}\n"
        f"HTTP Status: {req.http_status or 'N/A'}\n"
        f"Endpoint: {req.endpoint or 'N/A'}\n"
        f"Latency: {req.response_time_ms}ms\n"
        f"Message: {req.message}\n"
        f"Stack Trace: {(req.stack_trace or 'N/A')[:1500]}\n\n"
        "Return a JSON object with these exact keys:\n"
        "- error_explanation: specific 1-2 sentence probable root cause grounded in the evidence\n"
        "- summary: concise 1-line summary\n"
        "- immediate_steps: 1-2 immediate triage checks\n"
        "- suggested_steps: numbered 1..4 detailed resolution steps in one string\n"
        "- prevention_recommendations: 1-2 prevention measures\n"
        "- supporting_evidence: exact clues from the log supporting this diagnosis\n"
        "- confidence_score: number between 0.0 and 1.0\n"
        "- error_category: one of AUTHENTICATION_ERROR, AUTHORIZATION_ERROR, DATABASE_ERROR, NETWORK_DEPENDENCY_ERROR, API_ERROR, APPLICATION_EXCEPTION, MEMORY_ERROR, PERFORMANCE_TIMEOUT, CONFIGURATION_ERROR, GENERAL_ERROR\n"
        "- suggested_severity: strictly one of LOW, MEDIUM, HIGH, CRITICAL (single 401/404/400 = LOW; MySQL down/503/OOM = CRITICAL)"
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
                time.sleep(1.0 * (attempt + 1))
                continue
            response.raise_for_status()
            data = response.json()
            raw_text = data["candidates"][0]["content"]["parts"][0]["text"]
            parsed = _extract_json_block(raw_text)

            sev = str(parsed.get("suggested_severity", "MEDIUM")).upper()
            if sev not in {"LOW", "MEDIUM", "HIGH", "CRITICAL"}:
                sev = "MEDIUM"

            conf = float(parsed.get("confidence_score", 0.8))
            conf = max(0.0, min(1.0, conf))

            return AiExplainResponse(
                error_explanation=str(parsed.get("error_explanation", "")).strip() or req.message,
                summary=str(parsed.get("summary", f"[{req.log_level}] {req.service_name}")).strip(),
                suggested_steps=str(parsed.get("suggested_steps", "")).strip(),
                error_category=str(parsed.get("error_category", "GENERAL_ERROR")).upper(),
                suggested_severity=sev,
                supporting_evidence=str(parsed.get("supporting_evidence", "")).strip(),
                confidence_score=conf,
                immediate_steps=str(parsed.get("immediate_steps", "")).strip(),
                prevention_recommendations=str(parsed.get("prevention_recommendations", "")).strip(),
                analysis_source="GEMINI",
                model_used=model_name,
                disclaimer=DISCLAIMER,
            )
        except Exception as exc:
            last_error = type(exc).__name__
            if attempt < 2:
                time.sleep(0.8 * (attempt + 1))

    return _fallback_explanation(req, f"Gemini fallback: {last_error}")