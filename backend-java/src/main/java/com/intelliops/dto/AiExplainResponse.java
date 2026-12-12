package com.intelliops.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public class AiExplainResponse {

    @JsonProperty("error_explanation")
    private String errorExplanation;

    private String summary;

    @JsonProperty("suggested_steps")
    private String suggestedSteps;

    @JsonProperty("model_used")
    private String modelUsed;

    private String disclaimer;

    public AiExplainResponse() {
    }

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