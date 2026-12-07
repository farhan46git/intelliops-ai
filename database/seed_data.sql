USE intelliops_db;

-- 1. Sample Users (Parent Table)
INSERT IGNORE INTO users (id, full_name, email, password_hash, role) VALUES
(1, 'Aarav Sharma', 'aarav.admin@intelliops.local', '$2a$10$sampleHashPlaceholderAdmin1234567890', 'ADMIN'),
(2, 'Priya Verma', 'priya.eng@intelliops.local', '$2a$10$sampleHashPlaceholderEng123456789012', 'ENGINEER');

-- 2. Sample Services (Parent Table)
INSERT IGNORE INTO services (id, service_name, description, owner_email, status) VALUES
(1, 'auth-service', 'Handles user login, JWT tokens and session verification', 'auth-team@intelliops.local', 'ACTIVE'),
(2, 'payment-service', 'Processes UPI, card payments and transaction webhooks', 'payments-team@intelliops.local', 'ACTIVE'),
(3, 'order-service', 'Manages order creation, inventory check and status updates', 'orders-team@intelliops.local', 'ACTIVE');

-- 3. Sample Application Logs (Child of services)
INSERT IGNORE INTO application_logs (id, service_id, log_level, message, source_ip, response_time_ms, logged_at) VALUES
(1, 1, 'INFO', 'User login succeeded for userId=1042', '10.0.1.15', 45, '2026-12-07 10:05:00'),
(2, 2, 'WARN', 'Payment gateway response delayed: 2450ms threshold exceeded', '10.0.2.21', 2450, '2026-12-07 10:10:12'),
(3, 2, 'ERROR', 'NullPointerException in PaymentProcessor.chargeCard(): gatewayToken is null', '10.0.2.21', 3100, '2026-12-07 10:12:30'),
(4, 3, 'CRITICAL', 'Database connection pool exhausted: HikariPool-1 timeout after 30000ms', '10.0.3.10', 30000, '2026-12-07 10:15:45'),
(5, 1, 'INFO', 'JWT token refreshed successfully', '10.0.1.18', 22, '2026-12-07 10:18:00');

-- 4. Sample Anomaly Results (Child of application_logs)
INSERT IGNORE INTO anomaly_results (id, log_id, is_anomaly, anomaly_score, model_version) VALUES
(1, 3, TRUE, -0.72, 'isolation-forest-v1'),
(2, 4, TRUE, -0.89, 'isolation-forest-v1');

-- 5. Sample Incidents (Child of services, application_logs, users)
INSERT IGNORE INTO incidents (id, service_id, log_id, assigned_to, title, description, severity, status) VALUES
(1, 2, 3, 2, 'Payment Gateway NullPointerException', 'Repeated NullPointerException when gatewayToken is missing during checkout.', 'HIGH', 'IN_PROGRESS'),
(2, 3, 4, 2, 'Order Service DB Connection Pool Exhausted', 'HikariPool-1 connection timeout causing order failures.', 'CRITICAL', 'OPEN');

-- 6. Sample AI Analyses (Child of incidents)
INSERT IGNORE INTO ai_analyses (id, incident_id, error_explanation, summary, suggested_steps, model_used) VALUES
(1, 1, 'Suggested cause: PaymentProcessor received a null gatewayToken before calling chargeCard().', 'Null token caused checkout failure in payment-service.', '1. Validate gatewayToken before chargeCard(). 2. Check upstream token generator logs. 3. Add null-safe fallback error handling.', 'sample-seed-llm');

-- 7. Sample Incident History (Child of incidents, users)
INSERT IGNORE INTO incident_history (id, incident_id, changed_by, old_status, new_status, remarks) VALUES
(1, 1, 1, NULL, 'OPEN', 'Auto-created from anomaly detection'),
(2, 1, 2, 'OPEN', 'IN_PROGRESS', 'Assigned to Priya Verma for investigation');