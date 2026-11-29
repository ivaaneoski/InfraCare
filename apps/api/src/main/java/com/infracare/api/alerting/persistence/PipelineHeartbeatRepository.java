package com.infracare.api.alerting.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PipelineHeartbeatRepository
        extends JpaRepository<PipelineHeartbeatEntity, Integer> {}
