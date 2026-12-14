package com.intelliops.repository;

import com.intelliops.entity.AiAnalysis;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AiAnalysisRepository extends JpaRepository<AiAnalysis, Long> {

    Optional<AiAnalysis> findByIncidentId(Long incidentId);

    List<AiAnalysis> findByIncidentIdIn(List<Long> incidentIds);
}