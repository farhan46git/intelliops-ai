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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IncidentService {
    private static final Set<String> VALID_STATUSES = Set.of("OPEN", "ACKNOWLEDGED", "IN_PROGRESS", "RESOLVED", "CLOSED");
    private static final Set<String> VALID_SEVERITIES = Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL");

    private final IncidentRepository incidentRepository;
    private final AiAnalysisRepository aiAnalysisRepository;
    private final IncidentHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final MlClientService mlClientService;

    public IncidentService(
            IncidentRepository incidentRepository,
            AiAnalysisRepository aiAnalysisRepository,
            IncidentHistoryRepository historyRepository,
            UserRepository userRepository,
            MlClientService mlClientService) {
        this.incidentRepository = incidentRepository;
        this.aiAnalysisRepository = aiAnalysisRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.mlClientService = mlClientService;
    }

    @Transactional
    public Incident createAutoIncident(ApplicationLog log, boolean isAnomaly) {
        String serviceName = log.getService().getServiceName();

        // 1. Fetch AI explanation & suggested severity first (with safe fallback)
        Optional<AiExplainResponse> aiOpt = mlClientService.explainError(
                serviceName,
                log.getLogLevel(),
                log.getMessage(),
                log.getResponseTimeMs()
        );

        String severity = resolveSeverity(
                log.getLogLevel(),
                log.getMessage(),
                isAnomaly,
                aiOpt.orElse(null)
        );

        String rawTitle = "[" + severity + "] " + serviceName + ": " + log.getMessage();
        String title = rawTitle.length() > 200 ? rawTitle.substring(0, 197) + "..." : rawTitle;

        Incident incident = new Incident();
        incident.setService(log.getService());
        incident.setLog(log);
        incident.setTitle(title);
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

        if (aiOpt.isPresent()) {
            AiExplainResponse ai = aiOpt.get();
            String source = ai.getAnalysisSource() != null ? ai.getAnalysisSource() : "FALLBACK";
            String model = ai.getModelUsed() != null ? ai.getModelUsed() : "unknown";
            String modelLabel = source + " | " + model;
            if (modelLabel.length() > 100) {
                modelLabel = modelLabel.substring(0, 100);
            }

            AiAnalysis analysis = new AiAnalysis();
            analysis.setIncident(savedIncident);
            analysis.setErrorExplanation(ai.getErrorExplanation());
            analysis.setSummary(ai.getSummary());
            analysis.setSuggestedSteps(ai.getSuggestedSteps());
            analysis.setModelUsed(modelLabel);
            aiAnalysisRepository.save(analysis);
        }

        return savedIncident;
    }

    @Transactional(readOnly = true)
    public List<IncidentResponse> getIncidents(String status, String severity) {
        List<Incident> incidents;
        if (status != null && !status.isBlank()) {
            incidents = incidentRepository.findByStatusOrderByCreatedAtDesc(status.trim().toUpperCase());
        } else if (severity != null && !severity.isBlank()) {
            incidents = incidentRepository.findBySeverityOrderByCreatedAtDesc(severity.trim().toUpperCase());
        } else {
            incidents = incidentRepository.findAllByOrderByCreatedAtDesc();
        }

        return incidents.stream()
                .map(inc -> IncidentResponse.fromEntity(
                        inc,
                        aiAnalysisRepository.findByIncidentId(inc.getId()).orElse(null)))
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
                        "Invalid status. Allowed: OPEN, IN_PROGRESS, RESOLVED, CLOSED");
            }
            newStatus = normalized;
            incident.setStatus(newStatus);
        }

        Incident updated = incidentRepository.save(incident);

        IncidentHistory history = new IncidentHistory();
        history.setIncident(updated);
        history.setChangedBy(actor);
        history.setOldStatus(oldStatus);
        history.setNewStatus(newStatus);
        history.setRemarks(request.getRemarks() != null && !request.getRemarks().isBlank()
                ? request.getRemarks().trim()
                : "Incident updated");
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
        if ("CRITICAL".equalsIgnoreCase(logLevel)) {
            return "CRITICAL";
        }
        if ("ERROR".equalsIgnoreCase(logLevel)) {
            return isAnomaly ? "HIGH" : "MEDIUM";
        }
        return isAnomaly ? "MEDIUM" : "LOW";
    }
}