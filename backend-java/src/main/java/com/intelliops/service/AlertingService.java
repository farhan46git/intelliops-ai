package com.intelliops.service;

import com.intelliops.entity.Incident;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class AlertingService {

    private static final Logger log = LoggerFactory.getLogger(AlertingService.class);

    private final RestClient restClient;
    private final String webhookUrl;

    public AlertingService(@Value("${intelliops.alerts.webhook-url:}") String webhookUrl) {
        this.webhookUrl = webhookUrl == null ? "" : webhookUrl.trim();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public void notifyIfCriticalOrHigh(Incident incident, boolean isNew, String rootCause) {
        if (webhookUrl.isEmpty() || incident == null) {
            return;
        }
        String severity = incident.getSeverity() == null ? "" : incident.getSeverity().toUpperCase();
        if (!"HIGH".equals(severity) && !"CRITICAL".equals(severity)) {
            return;
        }

        String serviceName = incident.getService() != null ? incident.getService().getServiceName() : "unknown-service";
        String actionLabel = isNew ? "NEW INCIDENT" : "ESCALATED INCIDENT (x" + incident.getOccurrenceCount() + ")";
        String summaryText = String.format(
                "[%s] %s | Service: %s | %s | Root Cause: %s",
                severity,
                actionLabel,
                serviceName,
                incident.getTitle(),
                rootCause != null ? rootCause : "Pending AI analysis"
        );

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("text", summaryText);
        payload.put("incidentId", incident.getId());
        payload.put("service", serviceName);
        payload.put("severity", severity);
        payload.put("status", incident.getStatus());
        payload.put("occurrenceCount", incident.getOccurrenceCount());
        payload.put("isNew", isNew);
        payload.put("title", incident.getTitle());
        payload.put("rootCause", rootCause);
        payload.put("timestamp", LocalDateTime.now().toString());

        try {
            restClient.post()
                    .uri(webhookUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Webhook alert delivery failed for incident #{}: {}", incident.getId(), ex.getMessage());
        }
    }
}