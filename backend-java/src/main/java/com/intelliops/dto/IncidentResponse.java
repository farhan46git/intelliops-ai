package com.intelliops.dto;

import com.intelliops.entity.AiAnalysis;
import com.intelliops.entity.Incident;
import java.time.LocalDateTime;

public class IncidentResponse {

    private Long id;
    private Long serviceId;
    private String serviceName;
    private Long logId;
    private Long assignedToId;
    private String assignedToName;
    private String title;
    private String description;
    private String severity;
    private String status;
    private Integer occurrenceCount;
    private String aiSummary;
    private String aiExplanation;
    private String aiSuggestedSteps;
    private String aiModelUsed;
    private String aiErrorCategory;
    private String aiConfidenceLevel;
    private String aiSeverityJustification;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public IncidentResponse() {
    }

    public static IncidentResponse fromEntity(Incident incident, AiAnalysis ai) {
        IncidentResponse dto = new IncidentResponse();
        dto.setId(incident.getId());
        dto.setServiceId(incident.getService().getId());
        dto.setServiceName(incident.getService().getServiceName());
        if (incident.getLog() != null) {
            dto.setLogId(incident.getLog().getId());
        }
        if (incident.getAssignedTo() != null) {
            dto.setAssignedToId(incident.getAssignedTo().getId());
            dto.setAssignedToName(incident.getAssignedTo().getFullName());
        }
        dto.setTitle(incident.getTitle());
        dto.setDescription(incident.getDescription());
        dto.setSeverity(incident.getSeverity());
        dto.setStatus(incident.getStatus());
        dto.setOccurrenceCount(incident.getOccurrenceCount() != null ? incident.getOccurrenceCount() : 1);
        dto.setCreatedAt(incident.getCreatedAt());
        dto.setUpdatedAt(incident.getUpdatedAt());

        if (ai != null) {
            dto.setAiSummary(ai.getSummary());
            dto.setAiExplanation(ai.getErrorExplanation());
            dto.setAiSuggestedSteps(ai.getSuggestedSteps());
            dto.setAiModelUsed(ai.getModelUsed());
            dto.setAiErrorCategory(ai.getErrorCategory());
            dto.setAiConfidenceLevel(ai.getConfidenceLevel());
            dto.setAiSeverityJustification(ai.getSeverityJustification());
        }
        return dto;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getServiceId() {
        return serviceId;
    }

    public void setServiceId(Long serviceId) {
        this.serviceId = serviceId;
    }

    public String getServiceName() {
        return serviceName;
    }

    public void setServiceName(String serviceName) {
        this.serviceName = serviceName;
    }

    public Long getLogId() {
        return logId;
    }

    public void setLogId(Long logId) {
        this.logId = logId;
    }

    public Long getAssignedToId() {
        return assignedToId;
    }

    public void setAssignedToId(Long assignedToId) {
        this.assignedToId = assignedToId;
    }

    public String getAssignedToName() {
        return assignedToName;
    }

    public void setAssignedToName(String assignedToName) {
        this.assignedToName = assignedToName;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getSeverity() {
        return severity;
    }

    public void setSeverity(String severity) {
        this.severity = severity;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Integer getOccurrenceCount() {
        return occurrenceCount;
    }

    public void setOccurrenceCount(Integer occurrenceCount) {
        this.occurrenceCount = occurrenceCount;
    }

    public String getAiSummary() {
        return aiSummary;
    }

    public void setAiSummary(String aiSummary) {
        this.aiSummary = aiSummary;
    }

    public String getAiExplanation() {
        return aiExplanation;
    }

    public void setAiExplanation(String aiExplanation) {
        this.aiExplanation = aiExplanation;
    }

    public String getAiSuggestedSteps() {
        return aiSuggestedSteps;
    }

    public void setAiSuggestedSteps(String aiSuggestedSteps) {
        this.aiSuggestedSteps = aiSuggestedSteps;
    }

    public String getAiModelUsed() {
        return aiModelUsed;
    }

    public void setAiModelUsed(String aiModelUsed) {
        this.aiModelUsed = aiModelUsed;
    }

    public String getAiErrorCategory() {
        return aiErrorCategory;
    }

    public void setAiErrorCategory(String aiErrorCategory) {
        this.aiErrorCategory = aiErrorCategory;
    }

    public String getAiConfidenceLevel() {
        return aiConfidenceLevel;
    }

    public void setAiConfidenceLevel(String aiConfidenceLevel) {
        this.aiConfidenceLevel = aiConfidenceLevel;
    }

    public String getAiSeverityJustification() {
        return aiSeverityJustification;
    }

    public void setAiSeverityJustification(String aiSeverityJustification) {
        this.aiSeverityJustification = aiSeverityJustification;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}