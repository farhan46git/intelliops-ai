package com.intelliops.service;

import com.intelliops.dto.AiExplainResponse;
import com.intelliops.dto.MlAnalyzeRequest;
import com.intelliops.dto.MlAnalyzeResponse;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class MlClientService {

    private static final Logger logger = LoggerFactory.getLogger(MlClientService.class);

    private final RestClient restClient;

    public MlClientService(@Value("${ml.service.url}") String mlServiceUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(12000);

        this.restClient = RestClient.builder()
                .baseUrl(mlServiceUrl)
                .requestFactory(factory)
                .build();
    }

    public Optional<MlAnalyzeResponse> analyzeLog(
            String serviceName,
            String logLevel,
            String message,
            Integer responseTimeMs) {
        try {
            MlAnalyzeRequest payload = new MlAnalyzeRequest(
                    serviceName,
                    logLevel,
                    message,
                    responseTimeMs != null ? responseTimeMs : 0
            );

            MlAnalyzeResponse response = restClient.post()
                    .uri("/api/ml/analyze-log")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(MlAnalyzeResponse.class);

            return Optional.ofNullable(response);
        } catch (Exception ex) {
            logger.warn("Python ML service unavailable or failed: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    public Optional<AiExplainResponse> explainError(
            String serviceName,
            String logLevel,
            String message,
            Integer responseTimeMs) {
        return explainError(serviceName, logLevel, message, responseTimeMs, 1);
    }

    public Optional<AiExplainResponse> explainError(
            String serviceName,
            String logLevel,
            String message,
            Integer responseTimeMs,
            Integer occurrenceCount) {
        try {
            MlAnalyzeRequest payload = new MlAnalyzeRequest(
                    serviceName,
                    logLevel,
                    message,
                    responseTimeMs != null ? responseTimeMs : 0,
                    occurrenceCount
            );

            AiExplainResponse response = restClient.post()
                    .uri("/api/ai/explain-error")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(AiExplainResponse.class);

            return Optional.ofNullable(response);
        } catch (Exception ex) {
            logger.warn("Python AI explain service unavailable or failed: {}", ex.getMessage(), ex);
            return Optional.empty();
        }
    }
}