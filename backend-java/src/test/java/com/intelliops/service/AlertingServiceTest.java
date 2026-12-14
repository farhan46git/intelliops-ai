package com.intelliops.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import com.intelliops.entity.Incident;
import com.intelliops.entity.MonitoredService;
import org.junit.jupiter.api.Test;

class AlertingServiceTest {

    @Test
    void skipsCleanlyWhenWebhookUrlIsBlank() {
        AlertingService alertingService = new AlertingService("");
        MonitoredService svc = new MonitoredService();
        svc.setServiceName("payment-service");

        Incident incident = new Incident();
        incident.setId(101L);
        incident.setService(svc);
        incident.setSeverity("CRITICAL");
        incident.setStatus("OPEN");
        incident.setOccurrenceCount(1);
        incident.setTitle("[CRITICAL] payment-service: OutOfMemoryError");

        assertDoesNotThrow(() -> alertingService.notifyIfCriticalOrHigh(incident, true, "Heap exhausted"));
    }

    @Test
    void skipsCleanlyForLowSeverityEvenWhenWebhookConfigured() {
        AlertingService alertingService = new AlertingService("http://127.0.0.1:59999/webhook");
        Incident incident = new Incident();
        incident.setId(102L);
        incident.setSeverity("LOW");

        assertDoesNotThrow(() -> alertingService.notifyIfCriticalOrHigh(incident, true, "Invalid login"));
    }
}