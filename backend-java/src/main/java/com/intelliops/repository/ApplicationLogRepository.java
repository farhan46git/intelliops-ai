package com.intelliops.repository;

import com.intelliops.entity.ApplicationLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ApplicationLogRepository extends JpaRepository<ApplicationLog, Long> {

    List<ApplicationLog> findAllByOrderByLoggedAtDesc();

    List<ApplicationLog> findByLogLevelOrderByLoggedAtDesc(String logLevel);

    List<ApplicationLog> findByServiceIdOrderByLoggedAtDesc(Long serviceId);

    List<ApplicationLog> findByServiceIdAndLogLevelOrderByLoggedAtDesc(Long serviceId, String logLevel);

    List<ApplicationLog> findByMessageContainingIgnoreCaseOrderByLoggedAtDesc(String keyword);

    long countByLogLevel(String logLevel);
}