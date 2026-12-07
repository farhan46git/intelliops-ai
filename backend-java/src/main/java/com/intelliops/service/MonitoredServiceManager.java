package com.intelliops.service;

import com.intelliops.dto.ServiceRequest;
import com.intelliops.dto.ServiceResponse;
import com.intelliops.entity.MonitoredService;
import com.intelliops.exception.ResourceNotFoundException;
import com.intelliops.repository.MonitoredServiceRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MonitoredServiceManager {

    private final MonitoredServiceRepository serviceRepository;

    // Constructor Injection (Industry Best Practice)
    public MonitoredServiceManager(MonitoredServiceRepository serviceRepository) {
        this.serviceRepository = serviceRepository;
    }

    @Transactional
    public ServiceResponse createService(ServiceRequest request) {
        if (serviceRepository.existsByServiceName(request.getServiceName().trim())) {
            throw new IllegalArgumentException("Service already exists: " + request.getServiceName());
        }

        MonitoredService service = new MonitoredService();
        service.setServiceName(request.getServiceName().trim());
        service.setDescription(request.getDescription());
        service.setOwnerEmail(request.getOwnerEmail());
        service.setStatus("ACTIVE");

        MonitoredService saved = serviceRepository.save(service);
        return ServiceResponse.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public List<ServiceResponse> getAllServices() {
        return serviceRepository.findAll()
                .stream()
                .map(ServiceResponse::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public ServiceResponse getServiceById(Long id) {
        MonitoredService service = serviceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found with id: " + id));
        return ServiceResponse.fromEntity(service);
    }

    @Transactional
    public ServiceResponse updateService(Long id, ServiceRequest request) {
        MonitoredService existing = serviceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found with id: " + id));

        String newName = request.getServiceName().trim();
        if (!existing.getServiceName().equals(newName) && serviceRepository.existsByServiceName(newName)) {
            throw new IllegalArgumentException("Service already exists: " + newName);
        }

        existing.setServiceName(newName);
        existing.setDescription(request.getDescription());
        existing.setOwnerEmail(request.getOwnerEmail());

        MonitoredService updated = serviceRepository.save(existing);
        return ServiceResponse.fromEntity(updated);
    }

    @Transactional
    public void deleteService(Long id) {
        MonitoredService existing = serviceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found with id: " + id));
        serviceRepository.delete(existing);
    }
}