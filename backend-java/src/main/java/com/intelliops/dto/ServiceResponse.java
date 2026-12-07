package com.intelliops.dto;

import com.intelliops.entity.MonitoredService;
import java.time.LocalDateTime;

public class ServiceResponse {

    private Long id;
    private String serviceName;
    private String description;
    private String ownerEmail;
    private String status;
    private LocalDateTime createdAt;

    public ServiceResponse() {
    }

    public ServiceResponse(Long id, String serviceName, String description, String ownerEmail, String status, LocalDateTime createdAt) {
        this.id = id;
        this.serviceName = serviceName;
        this.description = description;
        this.ownerEmail = ownerEmail;
        this.status = status;
        this.createdAt = createdAt;
    }

    // Entity ko Response DTO mein badalne ka clean helper method
    public static ServiceResponse fromEntity(MonitoredService service) {
        return new ServiceResponse(
            service.getId(),
            service.getServiceName(),
            service.getDescription(),
            service.getOwnerEmail(),
            service.getStatus(),
            service.getCreatedAt()
        );
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getServiceName() {
        return serviceName;
    }

    public void setServiceName(String serviceName) {
        this.serviceName = serviceName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getOwnerEmail() {
        return ownerEmail;
    }

    public void setOwnerEmail(String ownerEmail) {
        this.ownerEmail = ownerEmail;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}