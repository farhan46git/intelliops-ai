package com.intelliops.service;

import com.intelliops.dto.LogIngestRequest;
import com.intelliops.dto.LogResponse;
import com.intelliops.dto.MlAnalyzeResponse;
import com.intelliops.entity.AnomalyResult;
import com.intelliops.entity.ApplicationLog;
import com.intelliops.entity.MonitoredService;
import com.intelliops.exception.ResourceNotFoundException;
import com.intelliops.repository.AnomalyResultRepository;
import com.intelliops.repository.ApplicationLogRepository;
import com.intelliops.repository.MonitoredServiceRepository;
import com.intelliops.util.LogParser;
import com.intelliops.util.LogSanitizer;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LogService {

    private final ApplicationLogRepository logRepository;
    private final MonitoredServiceRepository serviceRepository;
    private final AnomalyResultRepository anomalyResultRepository;
    private final MlClientService mlClientService;
    private final IncidentService incidentService;

    public LogService(
            ApplicationLogRepository logRepository,
            MonitoredServiceRepository serviceRepository,
            AnomalyResultRepository anomalyResultRepository,
            MlClientService mlClientService,
            IncidentService incidentService) {
        this.logRepository = logRepository;
        this.serviceRepository = serviceRepository;
        this.anomalyResultRepository = anomalyResultRepository;
        this.mlClientService = mlClientService;
        this.incidentService = incidentService;
    }

    @Transactional
    public LogResponse ingestLog(LogIngestRequest request) {
        MonitoredService service = serviceRepository.findByServiceName(request.getServiceName().trim())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Service not found: " + request.getServiceName()));

        String enrichedMessage = buildEnrichedMessage(request);
        String sanitizedMessage = LogSanitizer.redactSensitiveData(enrichedMessage);
        String resolvedLevel = LogParser.resolveLogLevel(request.getLogLevel(), sanitizedMessage);

        ApplicationLog log = new ApplicationLog();
        log.setService(service);
        log.setLogLevel(resolvedLevel);
        log.setMessage(sanitizedMessage);
        log.setSourceIp(request.getSourceIp());
        log.setResponseTimeMs(request.getResponseTimeMs() != null ? request.getResponseTimeMs() : 0);
        log.setRequestId(LogParser.extractRequestId(request.getRequestId(), sanitizedMessage));
        log.setTraceId(LogParser.extractTraceId(request.getTraceId(), sanitizedMessage));
        log.setHttpStatus(LogParser.extractHttpStatus(request.getHttpStatus(), sanitizedMessage));
        log.setEndpoint(LogParser.extractEndpoint(request.getEndpoint(), sanitizedMessage));
        log.setExceptionName(LogParser.extractExceptionName(request.getExceptionName(), sanitizedMessage));
        log.setLoggedAt(request.getLoggedAt() != null ? request.getLoggedAt() : LocalDateTime.now());

        ApplicationLog savedLog = logRepository.save(log);

        Optional<MlAnalyzeResponse> mlOpt = mlClientService.analyzeLog(
                service.getServiceName(),
                savedLog.getLogLevel(),
                savedLog.getMessage(),
                savedLog.getResponseTimeMs()
        );

        boolean isAnomaly = false;
        AnomalyResult savedAnomaly = null;
        if (mlOpt.isPresent()) {
            MlAnalyzeResponse ml = mlOpt.get();
            isAnomaly = Boolean.TRUE.equals(ml.getIsAnomaly());

            AnomalyResult anomaly = new AnomalyResult();
            anomaly.setLog(savedLog);
            anomaly.setIsAnomaly(isAnomaly);
            anomaly.setAnomalyScore(ml.getAnomalyScore() != null ? ml.getAnomalyScore() : 0.0);
            anomaly.setModelVersion(ml.getModelVersion() != null ? ml.getModelVersion() : "unknown");
            savedAnomaly = anomalyResultRepository.save(anomaly);
        }

        if (isAnomaly || "ERROR".equals(resolvedLevel)
                || "FATAL".equals(resolvedLevel) || "CRITICAL".equals(resolvedLevel)) {
            incidentService.createAutoIncident(savedLog, isAnomaly);
        }

        return LogResponse.fromEntity(savedLog, savedAnomaly);
    }

    @Transactional(readOnly = true)
    public List<LogResponse> getLogs(Long serviceId, String logLevel, String keyword, int page, int size) {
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

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 200);
        int fromIndex = Math.min(safePage * safeSize, logs.size());
        int toIndex = Math.min(fromIndex + safeSize, logs.size());
        List<ApplicationLog> pagedLogs = logs.subList(fromIndex, toIndex);

        if (pagedLogs.isEmpty()) {
            return List.of();
        }

        List<Long> logIds = pagedLogs.stream().map(ApplicationLog::getId).toList();
        Map<Long, AnomalyResult> anomalyMap = new HashMap<>();
        for (AnomalyResult ar : anomalyResultRepository.findByLogIdIn(logIds)) {
            if (ar.getLog() != null) {
                anomalyMap.put(ar.getLog().getId(), ar);
            }
        }

        return pagedLogs.stream()
                .map(log -> LogResponse.fromEntity(log, anomalyMap.get(log.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public LogResponse getLogById(Long id) {
        ApplicationLog log = logRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Log not found with id: " + id));
        AnomalyResult anomaly = anomalyResultRepository.findByLogId(log.getId()).orElse(null);
        return LogResponse.fromEntity(log, anomaly);
    }

    private String buildEnrichedMessage(LogIngestRequest request) {
        StringBuilder sb = new StringBuilder(request.getMessage().trim());
        if (request.getExceptionName() != null && !request.getExceptionName().isBlank()) {
            sb.append(" | Exception: ").append(request.getExceptionName().trim());
        }
        if (request.getHttpStatus() != null) {
            sb.append(" | HTTP ").append(request.getHttpStatus());
        }
        if (request.getEndpoint() != null && !request.getEndpoint().isBlank()) {
            sb.append(" | Endpoint: ").append(request.getEndpoint().trim());
        }
        if (request.getRequestId() != null && !request.getRequestId().isBlank()) {
            sb.append(" | Request ID: ").append(request.getRequestId().trim());
        }
        if (request.getStackTrace() != null && !request.getStackTrace().isBlank()) {
            String trace = request.getStackTrace().trim();
            if (trace.length() > 600) {
                trace = trace.substring(0, 600) + "...";
            }
            sb.append(" | Stack: ").append(trace);
        }
        return sb.toString();
    }
}