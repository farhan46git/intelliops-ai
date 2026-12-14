package com.intelliops.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public class MlAnalyzeRequest {

    @JsonProperty("service_name")
    private String serviceName;

    @JsonProperty("log_level")
    private String logLevel;

    private String message;

    @JsonProperty("response_time_ms")
    private Integer responseTimeMs;

    @JsonProperty("occurrence_count")
    private Integer occurrenceCount = 1;

    public MlAnalyzeRequest() {
    }

    public MlAnalyzeRequest(String serviceName, String logLevel, String message, Integer responseTimeMs) {
        this(serviceName, logLevel, message, responseTimeMs, 1);
    }

    public MlAnalyzeRequest(
            String serviceName,
            String logLevel,
            String message,
            Integer responseTimeMs,
            Integer occurrenceCount) {
        this.serviceName = serviceName;
        this.logLevel = logLevel;
        this.message = message;
        this.responseTimeMs = responseTimeMs;
        this.occurrenceCount = occurrenceCount != null && occurrenceCount > 0 ? occurrenceCount : 1;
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

    public Integer getResponseTimeMs() {
        return responseTimeMs;
    }

    public void setResponseTimeMs(Integer responseTimeMs) {
        this.responseTimeMs = responseTimeMs;
    }

    public Integer getOccurrenceCount() {
        return occurrenceCount;
    }

    public void setOccurrenceCount(Integer occurrenceCount) {
        this.occurrenceCount = occurrenceCount;
    }
}