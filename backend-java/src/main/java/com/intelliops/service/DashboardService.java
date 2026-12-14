package com.intelliops.service;

import com.intelliops.dto.DashboardStatsResponse;
import com.intelliops.repository.ApplicationLogRepository;
import com.intelliops.repository.IncidentRepository;
import com.intelliops.repository.MonitoredServiceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {

    private final MonitoredServiceRepository serviceRepository;
    private final ApplicationLogRepository logRepository;
    private final IncidentRepository incidentRepository;

    public DashboardService(
            MonitoredServiceRepository serviceRepository,
            ApplicationLogRepository logRepository,
            IncidentRepository incidentRepository) {
        this.serviceRepository = serviceRepository;
        this.logRepository = logRepository;
        this.incidentRepository = incidentRepository;
    }

    @Transactional(readOnly = true)
    public DashboardStatsResponse getStats() {
        DashboardStatsResponse stats = new DashboardStatsResponse();

        stats.setTotalServices(serviceRepository.count());
        stats.setTotalLogs(logRepository.count());
        stats.setInfoLogs(logRepository.countByLogLevel("INFO"));
        stats.setWarnLogs(logRepository.countByLogLevel("WARN"));
        stats.setErrorLogs(logRepository.countByLogLevel("ERROR"));
        stats.setCriticalLogs(logRepository.countByLogLevel("CRITICAL"));

        stats.setTotalIncidents(incidentRepository.count());
        stats.setOpenIncidents(incidentRepository.countByStatus("OPEN"));
        stats.setInProgressIncidents(incidentRepository.countByStatus("IN_PROGRESS"));
        stats.setResolvedIncidents(incidentRepository.countByStatus("RESOLVED"));

        return stats;
    }
}