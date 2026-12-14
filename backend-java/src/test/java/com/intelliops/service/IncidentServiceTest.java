package com.intelliops.service;

import com.intelliops.dto.AiExplainResponse;
import com.intelliops.entity.AiAnalysis;
import com.intelliops.entity.ApplicationLog;
import com.intelliops.entity.Incident;
import com.intelliops.entity.MonitoredService;
import com.intelliops.repository.AiAnalysisRepository;
import com.intelliops.repository.IncidentHistoryRepository;
import com.intelliops.repository.IncidentRepository;
import com.intelliops.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IncidentServiceTest {

    @Mock
    private IncidentRepository incidentRepository;

    @Mock
    private AiAnalysisRepository aiAnalysisRepository;

    @Mock
    private IncidentHistoryRepository historyRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private MlClientService mlClientService;

    @InjectMocks
    private IncidentService incidentService;

    @Test
    void createAutoIncident_whenNew_shouldUseAiSuggestedSeverityAndSaveAnalysis() {
        MonitoredService service = new MonitoredService();
        service.setId(1L);
        service.setServiceName("auth-service");

        ApplicationLog log = new ApplicationLog();
        log.setId(10L);
        log.setService(service);
        log.setLogLevel("ERROR");
        log.setMessage("InvalidCredentialsException HTTP 401");
        log.setResponseTimeMs(150);

        AiExplainResponse ai = new AiExplainResponse();
        ai.setErrorExplanation("User entered wrong password.");
        ai.setSummary("401 login failure");
        ai.setSuggestedSteps("1. Check credentials.");
        ai.setSuggestedSeverity("LOW");
        ai.setErrorCategory("AUTHENTICATION_ERROR");
        ai.setConfidenceLevel("HIGH");
        ai.setAnalysisSource("GEMINI");
        ai.setModelUsed("gemini-3.5-flash-lite");

        when(incidentRepository.findFirstByServiceIdAndFingerprintAndStatusInOrderByCreatedAtDesc(
                eq(1L), anyString(), any(List.class))).thenReturn(Optional.empty());
        when(mlClientService.explainError(eq("auth-service"), eq("ERROR"), anyString(), eq(150), eq(1)))
                .thenReturn(Optional.of(ai));
        when(incidentRepository.save(any(Incident.class))).thenAnswer(inv -> inv.getArgument(0));
        when(aiAnalysisRepository.findByIncidentId(any())).thenReturn(Optional.empty());

        Incident created = incidentService.createAutoIncident(log, false);

        assertEquals("LOW", created.getSeverity());
        assertEquals(1, created.getOccurrenceCount());

        ArgumentCaptor<AiAnalysis> aiCaptor = ArgumentCaptor.forClass(AiAnalysis.class);
        verify(aiAnalysisRepository).save(aiCaptor.capture());
        assertEquals("GEMINI | gemini-3.5-flash-lite", aiCaptor.getValue().getModelUsed());
        assertEquals("AUTHENTICATION_ERROR", aiCaptor.getValue().getErrorCategory());
    }

    @Test
    void createAutoIncident_whenDuplicateOpen_shouldIncrementOccurrenceCountInsteadOfCreatingNew() {
        MonitoredService service = new MonitoredService();
        service.setId(2L);
        service.setServiceName("database-service");

        ApplicationLog log = new ApplicationLog();
        log.setId(20L);
        log.setService(service);
        log.setLogLevel("ERROR");
        log.setMessage("Could not connect to MySQL at 127.0.0.1:3306");
        log.setResponseTimeMs(500);

        Incident existing = new Incident();
        existing.setId(99L);
        existing.setService(service);
        existing.setSeverity("CRITICAL");
        existing.setStatus("OPEN");
        existing.setOccurrenceCount(1);

        when(incidentRepository.findFirstByServiceIdAndFingerprintAndStatusInOrderByCreatedAtDesc(
                eq(2L), anyString(), any(List.class))).thenReturn(Optional.of(existing));
        when(incidentRepository.save(any(Incident.class))).thenAnswer(inv -> inv.getArgument(0));

        Incident result = incidentService.createAutoIncident(log, true);

        assertEquals(99L, result.getId());
        assertEquals(2, result.getOccurrenceCount());
        verify(mlClientService, never()).explainError(anyString(), anyString(), anyString(), anyInt(), anyInt());
    }
}