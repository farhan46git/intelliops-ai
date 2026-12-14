package com.intelliops.repository;

import com.intelliops.entity.AnomalyResult;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AnomalyResultRepository extends JpaRepository<AnomalyResult, Long> {

    Optional<AnomalyResult> findByLogId(Long logId);

    List<AnomalyResult> findByLogIdIn(List<Long> logIds);
}