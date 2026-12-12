package com.intelliops.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public class MlAnalyzeResponse {

    @JsonProperty("service_name")
    private String serviceName;

    @JsonProperty("log_level")
    private String logLevel;

    @JsonProperty("is_anomaly")
    private Boolean isAnomaly;

    @JsonProperty("anomaly_score")
    private Double anomalyScore;

    @JsonProperty("model_version")
    private String modelVersion;

    private String reason;

    public MlAnalyzeResponse() {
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

    public Boolean getIsAnomaly() {
        return isAnomaly;
    }

    public void setIsAnomaly(Boolean isAnomaly) {
        this.isAnomaly = isAnomaly;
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

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}