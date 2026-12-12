package com.intelliops.repository;

import com.intelliops.entity.Incident;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface IncidentRepository extends JpaRepository<Incident, Long> {

    List<Incident> findAllByOrderByCreatedAtDesc();

    List<Incident> findByStatusOrderByCreatedAtDesc(String status);

    List<Incident> findBySeverityOrderByCreatedAtDesc(String severity);

    long countByStatus(String status);

    long countBySeverity(String severity);
}