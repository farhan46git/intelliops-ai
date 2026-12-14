USE intelliops_db;

-- 1. Users Table (Engineers, Admins, Viewers)
CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(100) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(30) NOT NULL DEFAULT 'ENGINEER',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 2. Services Table (Applications jinke logs monitor honge)
CREATE TABLE IF NOT EXISTS services (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    service_name VARCHAR(100) NOT NULL UNIQUE,
    description VARCHAR(255),
    owner_email VARCHAR(150),
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 3. Application Logs Table (Raw + Structured logs storage)
CREATE TABLE IF NOT EXISTS application_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    service_id BIGINT NOT NULL,
    log_level VARCHAR(20) NOT NULL,
    message TEXT NOT NULL,
    source_ip VARCHAR(45),
    response_time_ms INT DEFAULT 0,
    request_id VARCHAR(80),
    trace_id VARCHAR(80),
    http_status INT,
    endpoint VARCHAR(255),
    exception_name VARCHAR(150),
    logged_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_logs_service FOREIGN KEY (service_id) REFERENCES services(id) ON DELETE CASCADE,
    INDEX idx_logs_service_level (service_id, log_level),
    INDEX idx_logs_logged_at (logged_at),
    INDEX idx_logs_request_id (request_id),
    INDEX idx_logs_http_status (http_status)
);

-- 4. Anomaly Results Table (Python Isolation Forest ML output)
CREATE TABLE IF NOT EXISTS anomaly_results (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    log_id BIGINT NOT NULL UNIQUE,
    is_anomaly BOOLEAN NOT NULL DEFAULT FALSE,
    anomaly_score DOUBLE NOT NULL,
    model_version VARCHAR(50) NOT NULL,
    detected_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_anomaly_log FOREIGN KEY (log_id) REFERENCES application_logs(id) ON DELETE CASCADE
);

-- 5. Incidents Table (Auto ya manually created incident tickets)
CREATE TABLE IF NOT EXISTS incidents (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    service_id BIGINT NOT NULL,
    log_id BIGINT,
    assigned_to BIGINT,
    title VARCHAR(200) NOT NULL,
    fingerprint VARCHAR(64),
    description TEXT,
    severity VARCHAR(20) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    occurrence_count INT NOT NULL DEFAULT 1,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_incident_service FOREIGN KEY (service_id) REFERENCES services(id) ON DELETE CASCADE,
    CONSTRAINT fk_incident_log FOREIGN KEY (log_id) REFERENCES application_logs(id) ON DELETE SET NULL,
    CONSTRAINT fk_incident_user FOREIGN KEY (assigned_to) REFERENCES users(id) ON DELETE SET NULL,
    INDEX idx_incidents_status_severity (status, severity),
    INDEX idx_incidents_service_fingerprint (service_id, fingerprint, status)
);

-- 6. AI Analyses Table (LLM se aaya explanation aur suggested steps)
CREATE TABLE IF NOT EXISTS ai_analyses (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    incident_id BIGINT NOT NULL UNIQUE,
    error_explanation TEXT NOT NULL,
    summary TEXT NOT NULL,
    error_category VARCHAR(60),
    confidence_level VARCHAR(20),
    severity_justification VARCHAR(255),
    suggested_steps TEXT NOT NULL,
    model_used VARCHAR(80) NOT NULL,
    generated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ai_incident FOREIGN KEY (incident_id) REFERENCES incidents(id) ON DELETE CASCADE
);

-- 7. Incident History Table (Audit trail: status kab aur kisne badla)
CREATE TABLE IF NOT EXISTS incident_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    incident_id BIGINT NOT NULL,
    changed_by BIGINT,
    old_status VARCHAR(30),
    new_status VARCHAR(30) NOT NULL,
    remarks VARCHAR(255),
    changed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_history_incident FOREIGN KEY (incident_id) REFERENCES incidents(id) ON DELETE CASCADE,
    CONSTRAINT fk_history_user FOREIGN KEY (changed_by) REFERENCES users(id) ON DELETE SET NULL
);