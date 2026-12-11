package com.intelliops.service;

import com.intelliops.dto.LogIngestRequest;
import com.intelliops.dto.LogResponse;
import com.intelliops.entity.ApplicationLog;
import com.intelliops.entity.MonitoredService;
import com.intelliops.exception.ResourceNotFoundException;
import com.intelliops.repository.ApplicationLogRepository;
import com.intelliops.repository.MonitoredServiceRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LogService {

    private static final Set<String> VALID_LEVELS = Set.of("INFO", "WARN", "ERROR", "CRITICAL");

    private final ApplicationLogRepository logRepository;
    private final MonitoredServiceRepository serviceRepository;

    public LogService(
            ApplicationLogRepository logRepository,
            MonitoredServiceRepository serviceRepository) {
        this.logRepository = logRepository;
        this.serviceRepository = serviceRepository;
    }

    @Transactional
    public LogResponse ingestLog(LogIngestRequest request) {
        MonitoredService service = serviceRepository.findByServiceName(request.getServiceName().trim())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Service not found: " + request.getServiceName()));

        String resolvedLevel = resolveLogLevel(request.getLogLevel(), request.getMessage());

        ApplicationLog log = new ApplicationLog();
        log.setService(service);
        log.setLogLevel(resolvedLevel);
        log.setMessage(request.getMessage().trim());
        log.setSourceIp(request.getSourceIp());
        log.setResponseTimeMs(request.getResponseTimeMs() != null ? request.getResponseTimeMs() : 0);
        log.setLoggedAt(request.getLoggedAt() != null ? request.getLoggedAt() : LocalDateTime.now());

        ApplicationLog saved = logRepository.save(log);
        return LogResponse.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public List<LogResponse> getLogs(Long serviceId, String logLevel, String keyword) {
        List<ApplicationLog> logs;

        if (keyword != null && !keyword.isBlank()) {
            logs = logRepository.findByMessageContainingIgnoreCaseOrderByLoggedAtDesc(keyword.trim());
        } else if (serviceId != null && logLevel != null && !logLevel.isBlank()) {
            logs = logRepository.findByServiceIdAndLogLevelOrderByLoggedAtDesc(
                    serviceId, logLevel.trim().toUpperCase());
        } else if (serviceId != null) {
            logs = logRepository.findByServiceIdOrderByLoggedAtDesc(serviceId);
        } else if (logLevel != null && !logLevel.isBlank()) {
            logs = logRepository.findByLogLevelOrderByLoggedAtDesc(logLevel.trim().toUpperCase());
        } else {
            logs = logRepository.findAllByOrderByLoggedAtDesc();
        }

        return logs.stream().map(LogResponse::fromEntity).toList();
    }

    @Transactional(readOnly = true)
    public LogResponse getLogById(Long id) {
        ApplicationLog log = logRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Log not found with id: " + id));
        return LogResponse.fromEntity(log);
    }

    private String resolveLogLevel(String providedLevel, String message) {
        if (providedLevel != null && !providedLevel.isBlank()) {
            String normalized = providedLevel.trim().toUpperCase();
            if (!VALID_LEVELS.contains(normalized)) {
                throw new IllegalArgumentException(
                        "Invalid log level. Allowed: INFO, WARN, ERROR, CRITICAL");
            }
            return normalized;
        }

        String lowerMsg = message.toLowerCase();
        if (lowerMsg.contains("critical") || lowerMsg.contains("fatal")
                || lowerMsg.contains("outofmemory") || lowerMsg.contains("exhausted")) {
            return "CRITICAL";
        }
        if (lowerMsg.contains("error") || lowerMsg.contains("exception")
                || lowerMsg.contains("failed") || lowerMsg.contains("timeout")) {
            return "ERROR";
        }
        if (lowerMsg.contains("warn") || lowerMsg.contains("slow")
                || lowerMsg.contains("delayed") || lowerMsg.contains("retry")) {
            return "WARN";
        }
        return "INFO";
    }
}