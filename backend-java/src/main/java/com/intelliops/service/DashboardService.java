package com.intelliops.service;

import com.intelliops.dto.DashboardStatsResponse;
import com.intelliops.entity.ApplicationLog;
import com.intelliops.entity.Incident;
import com.intelliops.repository.ApplicationLogRepository;
import com.intelliops.repository.IncidentRepository;
import com.intelliops.repository.MonitoredServiceRepository;
import org.springframework.stereotype.Service;

import java.util.List;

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

    public DashboardStatsResponse getStats() {
        DashboardStatsResponse stats = new DashboardStatsResponse();

        stats.setTotalServices(serviceRepository.count());

        List<ApplicationLog> logs = logRepository.findAll();
        stats.setTotalLogs(logs.size());

        long infoCount = 0;
        long warnCount = 0;
        long errorCount = 0;
        long criticalCount = 0;

        for (ApplicationLog log : logs) {
            String level = log.getLogLevel();
            if ("INFO".equalsIgnoreCase(level)) {
                infoCount++;
            } else if ("WARN".equalsIgnoreCase(level)) {
                warnCount++;
            } else if ("ERROR".equalsIgnoreCase(level)) {
                errorCount++;
            } else if ("CRITICAL".equalsIgnoreCase(level)) {
                criticalCount++;
            }
        }

        stats.setInfoLogs(infoCount);
        stats.setWarnLogs(warnCount);
        stats.setErrorLogs(errorCount);
        stats.setCriticalLogs(criticalCount);

        List<Incident> incidents = incidentRepository.findAll();
        stats.setTotalIncidents(incidents.size());

        long openCount = 0;
        long inProgressCount = 0;
        long resolvedCount = 0;

        for (Incident incident : incidents) {
            String status = incident.getStatus();
            if ("OPEN".equalsIgnoreCase(status)) {
                openCount++;
            } else if ("IN_PROGRESS".equalsIgnoreCase(status)) {
                inProgressCount++;
            } else if ("RESOLVED".equalsIgnoreCase(status)) {
                resolvedCount++;
            }
        }

        stats.setOpenIncidents(openCount);
        stats.setInProgressIncidents(inProgressCount);
        stats.setResolvedIncidents(resolvedCount);

        return stats;
    }
}