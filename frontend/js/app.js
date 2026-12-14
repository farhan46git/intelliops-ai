const API_BASE = "http://localhost:8080";
const TOKEN_KEY = "intelliops_token";
const USER_KEY = "intelliops_user";

let allIncidents = [];
let allLogs = [];
let allServices = [];
let selectedIncidentId = null;

const loginView = document.getElementById("loginView");
const dashboardView = document.getElementById("dashboardView");
const loginForm = document.getElementById("loginForm");
const loginError = document.getElementById("loginError");
const dashboardError = document.getElementById("dashboardError");
const userDisplay = document.getElementById("userDisplay");
const platformHealthPill = document.getElementById("platformHealthPill");

const incidentModal = document.getElementById("incidentModal");
const closeModalBtn = document.getElementById("closeModalBtn");
const updateIncidentForm = document.getElementById("updateIncidentForm");

function getToken() {
    return localStorage.getItem(TOKEN_KEY);
}

function escapeHtml(value) {
    if (value === null || value === undefined) return "";
    return String(value)
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;");
}

function formatDate(isoString) {
    if (!isoString) return "-";
    const d = new Date(isoString);
    return Number.isNaN(d.getTime()) ? isoString : d.toLocaleString();
}

async function apiFetch(path, options = {}) {
    const token = getToken();
    const headers = {
        "Content-Type": "application/json",
        ...(options.headers || {})
    };
    if (token) {
        headers["Authorization"] = `Bearer ${token}`;
    }

    const res = await fetch(`${API_BASE}${path}`, { ...options, headers });
    if (res.status === 401 || res.status === 403) {
        logout();
        throw new Error("Session expired. Please sign in again.");
    }
    if (!res.ok) {
        const text = await res.text();
        let errMsg = `Request failed (${res.status})`;
        try {
            const parsed = JSON.parse(text);
            errMsg = parsed.message || parsed.error || errMsg;
        } catch (_) {
            if (text) errMsg = text;
        }
        throw new Error(errMsg);
    }
    if (res.status === 204) return null;
    return res.json();
}

function showDashboard() {
    const userJson = localStorage.getItem(USER_KEY);
    if (userJson) {
        const user = JSON.parse(userJson);
        userDisplay.textContent = `${user.fullName || user.email} (${user.role || "USER"})`;
    }
    loginView.classList.add("hidden");
    dashboardView.classList.remove("hidden");
    loadAllData();
}

function logout() {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
    dashboardView.classList.add("hidden");
    loginView.classList.remove("hidden");
}

loginForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    loginError.classList.add("hidden");

    const email = document.getElementById("loginEmail").value.trim();
    const password = document.getElementById("loginPassword").value;

    try {
        const res = await fetch(`${API_BASE}/api/auth/login`, {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ email, password })
        });
        if (!res.ok) {
            throw new Error("Invalid email or password");
        }
        const data = await res.json();
        localStorage.setItem(TOKEN_KEY, data.token);
        localStorage.setItem(USER_KEY, JSON.stringify({
            fullName: data.fullName,
            email: data.email,
            role: data.role
        }));
        showDashboard();
    } catch (err) {
        loginError.textContent = err.message;
        loginError.classList.remove("hidden");
    }
});

document.getElementById("logoutBtn").addEventListener("click", logout);
document.getElementById("refreshBtn").addEventListener("click", loadAllData);

async function loadAllData() {
    dashboardError.classList.add("hidden");
    try {
        const [stats, incidents, logs, services, health] = await Promise.all([
            apiFetch("/api/dashboard/stats"),
            apiFetch("/api/incidents?page=0&size=100"),
            apiFetch("/api/logs?page=0&size=100"),
            apiFetch("/api/services"),
            apiFetch("/api/platform/health").catch(() => ({ mlService: "DOWN" }))
        ]);
        renderStats(stats);
        renderPlatformHealth(health);
        allIncidents = Array.isArray(incidents) ? incidents : [];
        allLogs = Array.isArray(logs) ? logs : [];
        allServices = Array.isArray(services) ? services : [];
        renderServices();
        renderIncidents();
        renderLogs();
    } catch (err) {
        dashboardError.textContent = `Could not refresh dashboard: ${err.message}`;
        dashboardError.classList.remove("hidden");
    }
}

function renderPlatformHealth(health) {
    if (!platformHealthPill) return;
    const mlStatus = health && health.mlService === "UP" ? "UP" : "DOWN";
    platformHealthPill.textContent = `ML/AI: ${mlStatus}`;
}

function renderStats(stats) {
    document.getElementById("kpiServices").textContent = stats.totalServices ?? 0;
    document.getElementById("kpiLogs").textContent = stats.totalLogs ?? 0;
    document.getElementById("kpiErrors").textContent =
        (stats.errorLogs ?? 0) + (stats.criticalLogs ?? 0);
    document.getElementById("kpiOpenIncidents").textContent = stats.openIncidents ?? 0;
    document.getElementById("kpiInProgress").textContent = stats.inProgressIncidents ?? 0;
    document.getElementById("kpiResolved").textContent = stats.resolvedIncidents ?? 0;

    const totalLogs = Math.max(stats.totalLogs || 1, 1);
    renderBarChart("logChartBars", [
        { label: "INFO", count: stats.infoLogs || 0, color: "#3b82f6" },
        { label: "WARN", count: stats.warnLogs || 0, color: "#f59e0b" },
        { label: "ERROR", count: stats.errorLogs || 0, color: "#f97316" },
        { label: "CRITICAL", count: stats.criticalLogs || 0, color: "#ef4444" }
    ], totalLogs);

    const totalInc = Math.max(stats.totalIncidents || 1, 1);
    renderBarChart("incidentChartBars", [
        { label: "OPEN", count: stats.openIncidents || 0, color: "#ef4444" },
        { label: "IN_PROGRESS", count: stats.inProgressIncidents || 0, color: "#06b6d4" },
        { label: "RESOLVED", count: stats.resolvedIncidents || 0, color: "#22c55e" }
    ], totalInc);
}

function renderBarChart(containerId, items, total) {
    const container = document.getElementById(containerId);
    container.innerHTML = items.map((item) => {
        const pct = Math.round((item.count / total) * 100);
        return `
            <div class="bar-row">
                <span>${item.label}</span>
                <div class="bar-track">
                    <div class="bar-fill" style="width:${pct}%; background:${item.color};"></div>
                </div>
                <span>${item.count}</span>
            </div>
        `;
    }).join("");
}

function renderServices() {
    const tbody = document.getElementById("servicesTableBody");
    if (!tbody) return;
    if (allServices.length === 0) {
        tbody.innerHTML = `<tr><td colspan="5" class="muted">No services registered.</td></tr>`;
        return;
    }
    tbody.innerHTML = allServices.map((svc) => `
        <tr>
            <td>#${svc.id}</td>
            <td><strong>${escapeHtml(svc.serviceName)}</strong></td>
            <td>${escapeHtml(svc.description || "-")}</td>
            <td>${escapeHtml(svc.ownerEmail || "-")}</td>
            <td><span class="badge badge-INFO">${escapeHtml(svc.status || "ACTIVE")}</span></td>
        </tr>
    `).join("");
}

function renderIncidents() {
    const filter = document.getElementById("incidentStatusFilter").value;
    const filtered = filter === "ALL"
        ? allIncidents
        : allIncidents.filter((inc) => inc.status === filter);

    const tbody = document.getElementById("incidentsTableBody");
    if (filtered.length === 0) {
        tbody.innerHTML = `<tr><td colspan="7" class="muted">No incidents found.</td></tr>`;
        return;
    }

    tbody.innerHTML = filtered.map((inc) => {
        const countBadge = (inc.occurrenceCount && inc.occurrenceCount > 1)
            ? ` <span class="badge badge-WARN">x${inc.occurrenceCount}</span>`
            : "";
        return `
            <tr>
                <td>#${inc.id}</td>
                <td>${escapeHtml(inc.serviceName || "-")}</td>
                <td>${escapeHtml(inc.title || "-")}${countBadge}</td>
                <td><span class="badge badge-${escapeHtml(inc.severity)}">${escapeHtml(inc.severity)}</span></td>
                <td><span class="badge badge-${escapeHtml(inc.status)}">${escapeHtml(inc.status)}</span></td>
                <td>${formatDate(inc.createdAt)}</td>
                <td>
                    <button class="btn btn-secondary" onclick="openIncidentModal(${inc.id})">Inspect / Update</button>
                </td>
            </tr>
        `;
    }).join("");
}

function renderLogs() {
    const keyword = document.getElementById("logSearchInput").value.trim().toLowerCase();
    const level = document.getElementById("logLevelFilter").value;

    const filtered = allLogs.filter((log) => {
        const matchLevel = level === "ALL" || log.logLevel === level;
        const matchText = !keyword
            || (log.message || "").toLowerCase().includes(keyword)
            || (log.serviceName || "").toLowerCase().includes(keyword)
            || (log.requestId || "").toLowerCase().includes(keyword);
        return matchLevel && matchText;
    });

    const tbody = document.getElementById("logsTableBody");
    if (filtered.length === 0) {
        tbody.innerHTML = `<tr><td colspan="7" class="muted">No logs found.</td></tr>`;
        return;
    }

    tbody.innerHTML = filtered.map((log) => {
        const isAnomaly = log.anomalyDetected ?? log.isAnomaly ?? log.anomaly ?? false;
        const anomalyBadge = isAnomaly
            ? `<span class="badge badge-CRITICAL">ANOMALY</span>`
            : `<span class="badge badge-INFO">NORMAL</span>`;
        const metaParts = [];
        if (log.httpStatus) metaParts.push(`HTTP ${log.httpStatus}`);
        if (log.endpoint) metaParts.push(log.endpoint);
        if (log.requestId) metaParts.push(log.requestId);
        const metaLine = metaParts.length > 0
            ? `<br><small class="muted">${escapeHtml(metaParts.join(" | "))}</small>`
            : "";
        return `
            <tr>
                <td>#${log.id}</td>
                <td>${escapeHtml(log.serviceName || "-")}</td>
                <td><span class="badge badge-${escapeHtml(log.logLevel)}">${escapeHtml(log.logLevel)}</span></td>
                <td>${escapeHtml(log.message)}${metaLine}</td>
                <td>${log.responseTimeMs ?? 0} ms</td>
                <td>${anomalyBadge}</td>
                <td>${formatDate(log.loggedAt)}</td>
            </tr>
        `;
    }).join("");
}

document.getElementById("incidentStatusFilter").addEventListener("change", renderIncidents);
document.getElementById("logLevelFilter").addEventListener("change", renderLogs);
document.getElementById("logSearchInput").addEventListener("input", renderLogs);

document.getElementById("registerServiceForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const msgEl = document.getElementById("serviceStatusMsg");
    const btn = document.getElementById("registerServiceBtn");
    msgEl.classList.add("hidden");
    msgEl.classList.remove("error-text");

    const payload = {
        serviceName: document.getElementById("newServiceName").value.trim(),
        description: document.getElementById("newServiceDesc").value.trim(),
        ownerEmail: document.getElementById("newServiceOwner").value.trim()
    };

    btn.disabled = true;
    btn.textContent = "Registering...";

    try {
        const created = await apiFetch("/api/services", {
            method: "POST",
            body: JSON.stringify(payload)
        });
        msgEl.textContent = `Service '${created.serviceName}' registered!`;
        msgEl.classList.remove("hidden");
        document.getElementById("newServiceName").value = "";
        document.getElementById("newServiceDesc").value = "";
        await loadAllData();
    } catch (err) {
        msgEl.textContent = `Failed to register service: ${err.message}`;
        msgEl.classList.add("error-text");
        msgEl.classList.remove("hidden");
    } finally {
        btn.disabled = false;
        btn.textContent = "Register Service";
    }
});

document.getElementById("ingestLogForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const statusEl = document.getElementById("ingestStatus");
    const sendBtn = document.getElementById("sendLogBtn");
    statusEl.classList.add("hidden");
    statusEl.classList.remove("error-text");

    const payload = {
        serviceName: document.getElementById("logService").value.trim(),
        message: document.getElementById("logMessage").value.trim(),
        sourceIp: document.getElementById("logIp").value.trim(),
        responseTimeMs: Number(document.getElementById("logLatency").value)
    };

    sendBtn.disabled = true;
    sendBtn.textContent = "Analyzing...";

    try {
        const created = await apiFetch("/api/logs", {
            method: "POST",
            body: JSON.stringify(payload)
        });
        statusEl.textContent = `Log #${created.id} ingested (${created.logLevel}). Dashboard refreshed!`;
        statusEl.classList.remove("hidden");
        document.getElementById("logMessage").value = "";
        await loadAllData();
    } catch (err) {
        statusEl.textContent = `Failed to ingest log: ${err.message}`;
        statusEl.classList.add("error-text");
        statusEl.classList.remove("hidden");
    } finally {
        sendBtn.disabled = false;
        sendBtn.textContent = "Send Log";
    }
});

window.openIncidentModal = async function (incidentId) {
    const inc = allIncidents.find((i) => i.id === incidentId);
    if (!inc) return;

    selectedIncidentId = incidentId;
    document.getElementById("modalTitle").textContent = `Incident #${inc.id}: ${inc.title}`;

    const metaParts = [];
    if (inc.aiErrorCategory) metaParts.push(`Category: ${inc.aiErrorCategory}`);
    if (inc.aiConfidenceLevel) metaParts.push(`Confidence: ${inc.aiConfidenceLevel}`);
    metaParts.push(`Occurrences: ${inc.occurrenceCount || 1}`);
    document.getElementById("modalAiMeta").textContent = metaParts.join(" | ");

    document.getElementById("modalAiExplanation").textContent =
        inc.aiExplanation || "No AI explanation available for this incident.";
    document.getElementById("modalSeverityReason").textContent =
        inc.aiSeverityJustification ? `Severity Justification: ${inc.aiSeverityJustification}` : "";
    document.getElementById("modalAiSteps").textContent =
        inc.aiSuggestedSteps || "No suggested steps available.";
    document.getElementById("modalAiModel").textContent =
        inc.aiModelUsed ? `Model: ${inc.aiModelUsed}` : "";

    document.getElementById("updateStatusSelect").value = inc.status || "OPEN";
    document.getElementById("updateRemarksInput").value = "";

    const historyList = document.getElementById("modalHistoryList");
    historyList.innerHTML = `<li class="muted">Loading history...</li>`;
    incidentModal.classList.remove("hidden");

    try {
        const history = await apiFetch(`/api/incidents/${incidentId}/history`);
        if (!history || history.length === 0) {
            historyList.innerHTML = `<li class="muted">No history entries yet.</li>`;
        } else {
            historyList.innerHTML = history.map((h) => `
                <li>
                    <strong>${escapeHtml(h.oldStatus || "NEW")} &rarr; ${escapeHtml(h.newStatus)}</strong>
                    by <em>${escapeHtml(h.changedBy)}</em> (${formatDate(h.changedAt)})
                    <br>Remarks: ${escapeHtml(h.remarks || "-")}
                </li>
            `).join("");
        }
    } catch (err) {
        historyList.innerHTML = `<li class="error-text">Failed to load history.</li>`;
    }
};

closeModalBtn.addEventListener("click", () => {
    incidentModal.classList.add("hidden");
});

updateIncidentForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    if (!selectedIncidentId) return;

    const status = document.getElementById("updateStatusSelect").value;
    const remarks = document.getElementById("updateRemarksInput").value.trim();

    try {
        await apiFetch(`/api/incidents/${selectedIncidentId}`, {
            method: "PUT",
            body: JSON.stringify({ status, remarks })
        });
        await loadAllData();
        await window.openIncidentModal(selectedIncidentId);
    } catch (err) {
        alert("Failed to update incident: " + err.message);
    }
});

document.getElementById("exportCsvBtn").addEventListener("click", () => {
    const header = ["ID", "Service", "Title", "Severity", "Status", "Occurrences", "CreatedAt"];
    const rows = allIncidents.map((i) => [
        i.id,
        `"${(i.serviceName || "").replace(/"/g, '""')}"`,
        `"${(i.title || "").replace(/"/g, '""')}"`,
        i.severity,
        i.status,
        i.occurrenceCount || 1,
        i.createdAt
    ].join(","));

    const csv = [header.join(","), ...rows].join("\n");
    const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = "intelliops-incidents-report.csv";
    link.click();
    URL.revokeObjectURL(url);
});

document.getElementById("printReportBtn").addEventListener("click", () => {
    window.print();
});

if (getToken()) {
    showDashboard();
}