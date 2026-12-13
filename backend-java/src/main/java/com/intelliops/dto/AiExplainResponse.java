package com.intelliops.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public class AiExplainResponse {

    @JsonProperty("error_explanation")
    private String errorExplanation;

    @JsonProperty("summary")
    private String summary;

    @JsonProperty("suggested_steps")
    private String suggestedSteps;

    @JsonProperty("error_category")
    private String errorCategory;

    @JsonProperty("suggested_severity")
    private String suggestedSeverity;

    @JsonProperty("analysis_source")
    private String analysisSource;

    @JsonProperty("model_used")
    private String modelUsed;

    @JsonProperty("disclaimer")
    private String disclaimer;

    public String getErrorExplanation() {
        return errorExplanation;
    }

    public void setErrorExplanation(String errorExplanation) {
        this.errorExplanation = errorExplanation;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getSuggestedSteps() {
        return suggestedSteps;
    }

    public void setSuggestedSteps(String suggestedSteps) {
        this.suggestedSteps = suggestedSteps;
    }

    public String getErrorCategory() {
        return errorCategory;
    }

    public void setErrorCategory(String errorCategory) {
        this.errorCategory = errorCategory;
    }

    public String getSuggestedSeverity() {
        return suggestedSeverity;
    }

    public void setSuggestedSeverity(String suggestedSeverity) {
        this.suggestedSeverity = suggestedSeverity;
    }

    public String getAnalysisSource() {
        return analysisSource;
    }

    public void setAnalysisSource(String analysisSource) {
        this.analysisSource = analysisSource;
    }

    public String getModelUsed() {
        return modelUsed;
    }

    public void setModelUsed(String modelUsed) {
        this.modelUsed = modelUsed;
    }

    public String getDisclaimer() {
        return disclaimer;
    }

    public void setDisclaimer(String disclaimer) {
        this.disclaimer = disclaimer;
    }
}