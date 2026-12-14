package com.intelliops.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class AiExplainResponse {

    @JsonProperty("error_explanation")
    private String errorExplanation;

    @JsonProperty("summary")
    private String summary;

    @JsonIgnore
    private String suggestedSteps;

    @JsonProperty("error_category")
    private String errorCategory;

    @JsonProperty("suggested_severity")
    private String suggestedSeverity;

    @JsonProperty("severity_justification")
    private String severityJustification;

    @JsonProperty("confidence_level")
    private String confidenceLevel;

    @JsonIgnore
    private List<String> supportingEvidence;

    @JsonIgnore
    private List<String> contributingFactors;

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

    @JsonIgnore
    public String getSuggestedSteps() {
        return suggestedSteps;
    }

    @JsonIgnore
    public void setSuggestedSteps(String suggestedSteps) {
        this.suggestedSteps = suggestedSteps;
    }

    @JsonProperty("suggested_steps")
    public void setSuggestedStepsRaw(Object raw) {
        if (raw == null) {
            this.suggestedSteps = null;
        } else if (raw instanceof List<?> list) {
            List<String> lines = new ArrayList<>();
            for (Object item : list) {
                if (item != null) {
                    lines.add(String.valueOf(item));
                }
            }
            this.suggestedSteps = String.join("\n", lines);
        } else {
            this.suggestedSteps = String.valueOf(raw);
        }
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

    public String getSeverityJustification() {
        return severityJustification;
    }

    public void setSeverityJustification(String severityJustification) {
        this.severityJustification = severityJustification;
    }

    public String getConfidenceLevel() {
        return confidenceLevel;
    }

    public void setConfidenceLevel(String confidenceLevel) {
        this.confidenceLevel = confidenceLevel;
    }

    @JsonIgnore
    public List<String> getSupportingEvidence() {
        return supportingEvidence;
    }

    @JsonIgnore
    public void setSupportingEvidence(List<String> supportingEvidence) {
        this.supportingEvidence = supportingEvidence;
    }

    @JsonProperty("supporting_evidence")
    public void setSupportingEvidenceRaw(Object raw) {
        this.supportingEvidence = toStringList(raw);
    }

    @JsonIgnore
    public List<String> getContributingFactors() {
        return contributingFactors;
    }

    @JsonIgnore
    public void setContributingFactors(List<String> contributingFactors) {
        this.contributingFactors = contributingFactors;
    }

    @JsonProperty("contributing_factors")
    public void setContributingFactorsRaw(Object raw) {
        this.contributingFactors = toStringList(raw);
    }

    private List<String> toStringList(Object raw) {
        if (raw == null) {
            return List.of();
        }
        if (raw instanceof List<?> list) {
            List<String> out = new ArrayList<>();
            for (Object item : list) {
                if (item != null) {
                    out.add(String.valueOf(item));
                }
            }
            return out;
        }
        return List.of(String.valueOf(raw));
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