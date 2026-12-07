package com.intelliops.repository;

import com.intelliops.entity.MonitoredService;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MonitoredServiceRepository extends JpaRepository<MonitoredService, Long> {

    Optional<MonitoredService> findByServiceName(String serviceName);

    boolean existsByServiceName(String serviceName);
}