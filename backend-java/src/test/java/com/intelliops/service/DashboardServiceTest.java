package com.intelliops.service;

import com.intelliops.dto.DashboardStatsResponse;
import com.intelliops.repository.ApplicationLogRepository;
import com.intelliops.repository.IncidentRepository;
import com.intelliops.repository.MonitoredServiceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private MonitoredServiceRepository serviceRepository;

    @Mock
    private ApplicationLogRepository logRepository;

    @Mock
    private IncidentRepository incidentRepository;

    @InjectMocks
    private DashboardService dashboardService;

    @Test
    void getStats_shouldAggregateLogLevelsAndIncidentStatuses() {
        when(serviceRepository.count()).thenReturn(4L);
        when(logRepository.count()).thenReturn(3L);
        when(logRepository.countByLogLevel("INFO")).thenReturn(1L);
        when(logRepository.countByLogLevel("WARN")).thenReturn(0L);
        when(logRepository.countByLogLevel("ERROR")).thenReturn(1L);
        when(logRepository.countByLogLevel("CRITICAL")).thenReturn(1L);

        when(incidentRepository.count()).thenReturn(2L);
        when(incidentRepository.countByStatus("OPEN")).thenReturn(1L);
        when(incidentRepository.countByStatus("IN_PROGRESS")).thenReturn(0L);
        when(incidentRepository.countByStatus("RESOLVED")).thenReturn(1L);

        DashboardStatsResponse stats = dashboardService.getStats();

        assertEquals(4L, stats.getTotalServices());
        assertEquals(3L, stats.getTotalLogs());
        assertEquals(1L, stats.getInfoLogs());
        assertEquals(0L, stats.getWarnLogs());
        assertEquals(1L, stats.getErrorLogs());
        assertEquals(1L, stats.getCriticalLogs());
        assertEquals(2L, stats.getTotalIncidents());
        assertEquals(1L, stats.getOpenIncidents());
        assertEquals(0L, stats.getInProgressIncidents());
        assertEquals(1L, stats.getResolvedIncidents());

        verify(serviceRepository, times(1)).count();
        verify(logRepository, times(1)).count();
        verify(incidentRepository, times(1)).count();
    }

    @Test
    void getStats_whenEmpty_shouldReturnAllZeros() {
        when(serviceRepository.count()).thenReturn(0L);
        when(logRepository.count()).thenReturn(0L);
        when(incidentRepository.count()).thenReturn(0L);

        DashboardStatsResponse stats = dashboardService.getStats();

        assertEquals(0L, stats.getTotalServices());
        assertEquals(0L, stats.getTotalLogs());
        assertEquals(0L, stats.getTotalIncidents());
    }
}