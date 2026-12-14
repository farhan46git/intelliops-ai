package com.intelliops.dto;

import com.intelliops.entity.AnomalyResult;
import com.intelliops.entity.ApplicationLog;
import java.time.LocalDateTime;

public class LogResponse {

    private Long id;
    private Long serviceId;
    private String serviceName;
    private String logLevel;
    private String message;
    private String sourceIp;
    private Integer responseTimeMs;
    private String requestId;
    private String traceId;
    private Integer httpStatus;
    private String endpoint;
    private String exceptionName;
    private LocalDateTime loggedAt;
    private LocalDateTime createdAt;
    private Boolean anomalyDetected;
    private Double anomalyScore;
    private String modelVersion;

    public LogResponse() {
    }

    public static LogResponse fromEntity(ApplicationLog log) {
        return fromEntity(log, null);
    }

    public static LogResponse fromEntity(ApplicationLog log, AnomalyResult anomaly) {
        LogResponse dto = new LogResponse();
        dto.setId(log.getId());
        dto.setServiceId(log.getService().getId());
        dto.setServiceName(log.getService().getServiceName());
        dto.setLogLevel(log.getLogLevel());
        dto.setMessage(log.getMessage());
        dto.setSourceIp(log.getSourceIp());
        dto.setResponseTimeMs(log.getResponseTimeMs());
        dto.setRequestId(log.getRequestId());
        dto.setTraceId(log.getTraceId());
        dto.setHttpStatus(log.getHttpStatus());
        dto.setEndpoint(log.getEndpoint());
        dto.setExceptionName(log.getExceptionName());
        dto.setLoggedAt(log.getLoggedAt());
        dto.setCreatedAt(log.getCreatedAt());
        if (anomaly != null) {
            dto.setAnomalyDetected(anomaly.getIsAnomaly());
            dto.setAnomalyScore(anomaly.getAnomalyScore());
            dto.setModelVersion(anomaly.getModelVersion());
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

    public String getLogLevel() {
        return logLevel;
    }

    public void setLogLevel(String logLevel) {
        this.logLevel = logLevel;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getSourceIp() {
        return sourceIp;
    }

    public void setSourceIp(String sourceIp) {
        this.sourceIp = sourceIp;
    }

    public Integer getResponseTimeMs() {
        return responseTimeMs;
    }

    public void setResponseTimeMs(Integer responseTimeMs) {
        this.responseTimeMs = responseTimeMs;
    }

    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }

    public void setHttpStatus(Integer httpStatus) {
        this.httpStatus = httpStatus;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public String getExceptionName() {
        return exceptionName;
    }

    public void setExceptionName(String exceptionName) {
        this.exceptionName = exceptionName;
    }

    public LocalDateTime getLoggedAt() {
        return loggedAt;
    }

    public void setLoggedAt(LocalDateTime loggedAt) {
        this.loggedAt = loggedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public Boolean getAnomalyDetected() {
        return anomalyDetected;
    }

    public void setAnomalyDetected(Boolean anomalyDetected) {
        this.anomalyDetected = anomalyDetected;
    }

    public Double getAnomalyScore() {
        return anomalyScore;
    }

    public void setAnomalyScore(Double anomalyScore) {
        this.anomalyScore = anomalyScore;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public void setModelVersion(String modelVersion) {
        this.modelVersion = modelVersion;
    }
}