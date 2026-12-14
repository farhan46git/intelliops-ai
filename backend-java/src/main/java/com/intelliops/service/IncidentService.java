package com.intelliops.service;

import com.intelliops.dto.AiExplainResponse;
import com.intelliops.dto.IncidentResponse;
import com.intelliops.dto.IncidentUpdateRequest;
import com.intelliops.entity.AiAnalysis;
import com.intelliops.entity.ApplicationLog;
import com.intelliops.entity.Incident;
import com.intelliops.entity.IncidentHistory;
import com.intelliops.entity.User;
import com.intelliops.exception.ResourceNotFoundException;
import com.intelliops.repository.AiAnalysisRepository;
import com.intelliops.repository.IncidentHistoryRepository;
import com.intelliops.repository.IncidentRepository;
import com.intelliops.repository.UserRepository;
import com.intelliops.util.LogSanitizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IncidentService {

    private static final Set<String> VALID_STATUSES = Set.of(
            "OPEN", "ACKNOWLEDGED", "IN_PROGRESS", "RESOLVED", "CLOSED");
    private static final List<String> ACTIVE_STATUSES = List.of(
            "OPEN", "ACKNOWLEDGED", "IN_PROGRESS");
    private static final Set<String> VALID_SEVERITIES = Set.of(
            "LOW", "MEDIUM", "HIGH", "CRITICAL");

    private final IncidentRepository incidentRepository;
    private final AiAnalysisRepository aiAnalysisRepository;
    private final IncidentHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final MlClientService mlClientService;
    private final AlertingService alertingService;

    public IncidentService(
            IncidentRepository incidentRepository,
            AiAnalysisRepository aiAnalysisRepository,
            IncidentHistoryRepository historyRepository,
            UserRepository userRepository,
            MlClientService mlClientService) {
        this(incidentRepository, aiAnalysisRepository, historyRepository, userRepository, mlClientService, null);
    }

    @Autowired
    public IncidentService(
            IncidentRepository incidentRepository,
            AiAnalysisRepository aiAnalysisRepository,
            IncidentHistoryRepository historyRepository,
            UserRepository userRepository,
            MlClientService mlClientService,
            AlertingService alertingService) {
        this.incidentRepository = incidentRepository;
        this.aiAnalysisRepository = aiAnalysisRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.mlClientService = mlClientService;
        this.alertingService = alertingService;
    }

    @Transactional
    public Incident createAutoIncident(ApplicationLog log, boolean isAnomaly) {
        String serviceName = log.getService().getServiceName();
        String fingerprint = LogSanitizer.computeFingerprint(serviceName, log.getMessage());

        Optional<Incident> existingOpt = incidentRepository
                .findFirstByServiceIdAndFingerprintAndStatusInOrderByCreatedAtDesc(
                        log.getService().getId(), fingerprint, ACTIVE_STATUSES);

        if (existingOpt.isPresent()) {
            return handleRecurringIncident(existingOpt.get(), log, isAnomaly);
        }

        Optional<AiExplainResponse> aiOpt = mlClientService.explainError(
                serviceName,
                log.getLogLevel(),
                log.getMessage(),
                log.getResponseTimeMs(),
                1
        );

        String severity = resolveSeverity(
                log.getLogLevel(),
                log.getMessage(),
                isAnomaly,
                aiOpt.orElse(null)
        );

        Incident incident = new Incident();
        incident.setService(log.getService());
        incident.setLog(log);
        incident.setFingerprint(fingerprint);
        incident.setOccurrenceCount(1);
        incident.setTitle(buildTitle(severity, serviceName, log.getMessage()));
        incident.setDescription(log.getMessage());
        incident.setSeverity(severity);
        incident.setStatus("OPEN");

        Incident savedIncident = incidentRepository.save(incident);

        IncidentHistory history = new IncidentHistory();
        history.setIncident(savedIncident);
        history.setOldStatus(null);
        history.setNewStatus("OPEN");
        history.setRemarks(isAnomaly
                ? "Auto-created from ML anomaly detection"
                : "Auto-created from " + log.getLogLevel() + " log");
        historyRepository.save(history);

        saveOrUpdateAiAnalysis(savedIncident, aiOpt.orElse(null), log);

        if (alertingService != null) {
            String rootCause = aiOpt.map(AiExplainResponse::getSummary).orElse(savedIncident.getTitle());
            alertingService.notifyIfCriticalOrHigh(savedIncident, true, rootCause);
        }

        return savedIncident;
    }

    private Incident handleRecurringIncident(Incident existing, ApplicationLog log, boolean isAnomaly) {
        int newCount = (existing.getOccurrenceCount() != null ? existing.getOccurrenceCount() : 1) + 1;
        existing.setOccurrenceCount(newCount);
        existing.setLog(log);

        boolean escalated = false;
        if (newCount == 3 || newCount == 5 || newCount % 10 == 0) {
            Optional<AiExplainResponse> aiOpt = mlClientService.explainError(
                    log.getService().getServiceName(),
                    log.getLogLevel(),
                    log.getMessage(),
                    log.getResponseTimeMs(),
                    newCount
            );
            String newSeverity = resolveSeverity(
                    log.getLogLevel(),
                    log.getMessage(),
                    isAnomaly,
                    aiOpt.orElse(null)
            );
            if (!newSeverity.equals(existing.getSeverity())) {
                existing.setSeverity(newSeverity);
                existing.setTitle(buildTitle(
                        newSeverity, log.getService().getServiceName(), log.getMessage()));
                escalated = true;
            }
            if (aiOpt.isPresent()) {
                saveOrUpdateAiAnalysis(existing, aiOpt.get(), log);
            }
        }

        Incident updated = incidentRepository.save(existing);

        IncidentHistory history = new IncidentHistory();
        history.setIncident(updated);
        history.setOldStatus(updated.getStatus());
        history.setNewStatus(updated.getStatus());
        history.setRemarks("Recurring occurrence #" + newCount + " detected from " + log.getLogLevel() + " log");
        historyRepository.save(history);

        if (alertingService != null && (escalated || newCount == 3 || newCount == 5 || newCount % 10 == 0)) {
            String rootCause = aiAnalysisRepository.findByIncidentId(updated.getId())
                    .map(AiAnalysis::getSummary)
                    .orElse(updated.getTitle());
            alertingService.notifyIfCriticalOrHigh(updated, false, rootCause);
        }

        return updated;
    }

    private void saveOrUpdateAiAnalysis(Incident incident, AiExplainResponse ai, ApplicationLog log) {
        AiAnalysis analysis = aiAnalysisRepository.findByIncidentId(incident.getId())
                .orElseGet(AiAnalysis::new);
        analysis.setIncident(incident);

        if (ai != null) {
            String source = ai.getAnalysisSource() != null ? ai.getAnalysisSource() : "FALLBACK";
            String model = ai.getModelUsed() != null ? ai.getModelUsed() : "unknown";
            String modelLabel = truncate(source + " | " + model, 80);

            analysis.setErrorExplanation(nonBlank(ai.getErrorExplanation(), "Analysis unavailable."));
            analysis.setSummary(nonBlank(ai.getSummary(), "Incident logged for " + log.getService().getServiceName()));
            analysis.setSuggestedSteps(nonBlank(ai.getSuggestedSteps(), "1. Inspect service logs."));
            analysis.setErrorCategory(truncate(ai.getErrorCategory(), 60));
            analysis.setConfidenceLevel(truncate(ai.getConfidenceLevel(), 20));
            analysis.setSeverityJustification(truncate(ai.getSeverityJustification(), 255));
            analysis.setModelUsed(modelLabel);
        } else {
            analysis.setErrorExplanation(
                    "Python AI service was unreachable during ingestion. Logged message: " + log.getMessage());
            analysis.setSummary("Local fallback recorded for " + log.getService().getServiceName());
            analysis.setSuggestedSteps(
                    "1. Verify Python AI service is running on port 8000. 2. Inspect "
                            + log.getService().getServiceName() + " logs around " + log.getLoggedAt() + ".");
            analysis.setErrorCategory("UNCLASSIFIED_LOCAL_FALLBACK");
            analysis.setConfidenceLevel("LOW");
            analysis.setSeverityJustification("Python AI service unavailable; Java local fallback applied.");
            analysis.setModelUsed("FALLBACK | java-local-fallback");
        }
        aiAnalysisRepository.save(analysis);
    }

    private String buildTitle(String severity, String serviceName, String message) {
        String rawTitle = "[" + severity + "] " + serviceName + ": " + message;
        return rawTitle.length() > 200 ? rawTitle.substring(0, 197) + "..." : rawTitle;
    }

    private String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }

    private String nonBlank(String value, String fallback) {
        return (value != null && !value.isBlank()) ? value : fallback;
    }

    @Transactional(readOnly = true)
    public List<IncidentResponse> getIncidents(String status, String severity, int page, int size) {
        List<Incident> incidents;
        if (status != null && !status.isBlank()) {
            incidents = incidentRepository.findByStatusOrderByCreatedAtDesc(status.trim().toUpperCase());
        } else if (severity != null && !severity.isBlank()) {
            incidents = incidentRepository.findBySeverityOrderByCreatedAtDesc(severity.trim().toUpperCase());
        } else {
            incidents = incidentRepository.findAllByOrderByCreatedAtDesc();
        }

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 200);
        int fromIndex = Math.min(safePage * safeSize, incidents.size());
        int toIndex = Math.min(fromIndex + safeSize, incidents.size());
        List<Incident> pagedIncidents = incidents.subList(fromIndex, toIndex);

        if (pagedIncidents.isEmpty()) {
            return List.of();
        }

        List<Long> incidentIds = pagedIncidents.stream().map(Incident::getId).toList();
        Map<Long, AiAnalysis> aiMap = new HashMap<>();
        for (AiAnalysis ai : aiAnalysisRepository.findByIncidentIdIn(incidentIds)) {
            if (ai.getIncident() != null) {
                aiMap.put(ai.getIncident().getId(), ai);
            }
        }

        return pagedIncidents.stream()
                .map(inc -> IncidentResponse.fromEntity(inc, aiMap.get(inc.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public IncidentResponse getIncidentById(Long id) {
        Incident incident = incidentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found with id: " + id));
        AiAnalysis ai = aiAnalysisRepository.findByIncidentId(incident.getId()).orElse(null);
        return IncidentResponse.fromEntity(incident, ai);
    }

    @Transactional
    public IncidentResponse updateIncident(Long id, IncidentUpdateRequest request, String actorEmail) {
        Incident incident = incidentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Incident not found with id: " + id));

        User actor = userRepository.findByEmail(actorEmail).orElse(null);
        String oldStatus = incident.getStatus();
        String newStatus = oldStatus;

        if (request.getAssignedToUserId() != null) {
            User assignee = userRepository.findById(request.getAssignedToUserId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "User not found with id: " + request.getAssignedToUserId()));
            incident.setAssignedTo(assignee);
        }

        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            String normalized = request.getStatus().trim().toUpperCase();
            if (!VALID_STATUSES.contains(normalized)) {
                throw new IllegalArgumentException(
                        "Invalid status. Allowed: OPEN, ACKNOWLEDGED, IN_PROGRESS, RESOLVED, CLOSED");
            }
            newStatus = normalized;
            incident.setStatus(newStatus);
        }

        Incident updated = incidentRepository.save(incident);

        String defaultRemark = ("RESOLVED".equals(oldStatus) || "CLOSED".equals(oldStatus))
                && ("OPEN".equals(newStatus) || "IN_PROGRESS".equals(newStatus))
                ? "Incident reopened"
                : "Incident updated";

        IncidentHistory history = new IncidentHistory();
        history.setIncident(updated);
        history.setChangedBy(actor);
        history.setOldStatus(oldStatus);
        history.setNewStatus(newStatus);
        history.setRemarks(request.getRemarks() != null && !request.getRemarks().isBlank()
                ? request.getRemarks().trim()
                : defaultRemark);
        historyRepository.save(history);

        AiAnalysis ai = aiAnalysisRepository.findByIncidentId(updated.getId()).orElse(null);
        return IncidentResponse.fromEntity(updated, ai);
    }

    @Transactional(readOnly = true)
    public List<Object> getIncidentHistory(Long incidentId) {
        if (!incidentRepository.existsById(incidentId)) {
            throw new ResourceNotFoundException("Incident not found with id: " + incidentId);
        }

        List<IncidentHistory> entries = historyRepository.findByIncidentIdOrderByChangedAtDesc(incidentId);
        List<Object> result = new ArrayList<>();
        for (IncidentHistory entry : entries) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", entry.getId());
            item.put("oldStatus", entry.getOldStatus());
            item.put("newStatus", entry.getNewStatus());
            item.put("remarks", entry.getRemarks());
            item.put("changedBy", entry.getChangedBy() != null ? entry.getChangedBy().getFullName() : "SYSTEM");
            item.put("changedAt", entry.getChangedAt());
            result.add(item);
        }
        return result;
    }

    private String resolveSeverity(String logLevel, String message, boolean isAnomaly, AiExplainResponse ai) {
        if (ai != null && ai.getSuggestedSeverity() != null) {
            String aiSev = ai.getSuggestedSeverity().trim().toUpperCase();
            if (VALID_SEVERITIES.contains(aiSev)) {
                return aiSev;
            }
        }
        String msgLower = message != null ? message.toLowerCase() : "";
        if (msgLower.contains("401") || msgLower.contains("invalidcredentials")
                || msgLower.contains("unauthorized") || msgLower.contains("404")) {
            return "LOW";
        }
        if ("CRITICAL".equalsIgnoreCase(logLevel) || "FATAL".equalsIgnoreCase(logLevel)) {
            return "CRITICAL";
        }
        if ("ERROR".equalsIgnoreCase(logLevel)) {
            return isAnomaly ? "HIGH" : "MEDIUM";
        }
        return isAnomaly ? "MEDIUM" : "LOW";
    }
}