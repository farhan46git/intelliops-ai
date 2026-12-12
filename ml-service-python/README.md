# IntelliOps AI

AI-Powered IT Operations, Log Monitoring, Anomaly Detection & Intelligent Incident Management Platform.

## Architecture
Frontend (HTML/CSS/JS) -> Java 21 Spring Boot REST API (Port 8080) -> MySQL 9 (intelliops_db) + Python FastAPI ML/AI Microservice (Port 8000)

## Tech Stack
- **Backend:** Java 21, Spring Boot 3.4.1, Spring Data JPA, Hibernate, Spring Security, JWT (JJWT 0.12.6), Maven
- **Database:** MySQL (`intelliops_db`, 7 normalized tables with FK constraints & indexes)
- **ML & AI Service:** Python 3.14, FastAPI, Uvicorn, NumPy, Pandas, Joblib (Isolation Forest Anomaly Detection + LLM/Rule-Based Root-Cause Explainer)
- **Frontend:** HTML5, CSS3, Vanilla JavaScript (Fetch API, KPI Dashboard, CSV & Print Reports)
- **Testing & DevOps:** JUnit 5, Mockito, Pytest, Postman, Docker & Docker Compose

## Key Features
1. **JWT Role-Based Security:** Stateless authentication with BCrypt password hashing and `ADMIN` / `USER` authorization.
2. **Real-Time Log Ingestion & Severity Classification:** Automatic `INFO`, `WARN`, `ERROR`, and `CRITICAL` tagging.
3. **ML Anomaly Detection:** Unsupervised Isolation Forest model scoring logs on severity, latency, message length, and error keywords.
4. **AI Root-Cause Analysis & Auto-Triage:** Automatic incident creation on anomalies/critical errors with AI explanation, suggested steps, and immutable `incident_history` audit trail.
5. **Operations Dashboard:** Live KPI cards, severity/status charts, log filtering, incident resolution workflow, and CSV/Print reporting.

## Quick Start (Local)
1. **Database:** Run `database/schema.sql` and `database/seed_data.sql` in MySQL.
2. **Python ML/AI Service (Port 8000):**
   ```powershell
   cd ml-service-python
   .\venv\Scripts\Activate.ps1
   python -m uvicorn app.main:app --reload --port 8000