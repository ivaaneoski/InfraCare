package com.infracare.api.recovery.persistence;

import com.infracare.contracts.WorkerTaskStatus;
import com.infracare.contracts.WorkerTaskType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface WorkerTaskRepository extends JpaRepository<WorkerTaskEntity, UUID> {

    @Query(value = "SELECT nextval('worker_task_ref_seq')", nativeQuery = true)
    long nextReferenceNumber();

    List<WorkerTaskEntity> findByIncidentIdOrderByRequestedAtDesc(UUID incidentId);

    Optional<WorkerTaskEntity> findTopByIncidentIdAndTaskTypeAndStatusOrderByFinishedAtDesc(
            UUID incidentId, WorkerTaskType taskType, WorkerTaskStatus status);

    Optional<WorkerTaskEntity> findTopByIncidentIdAndTaskTypeAndStatusInOrderByRequestedAtDesc(
            UUID incidentId, WorkerTaskType taskType, List<WorkerTaskStatus> statuses);

    List<WorkerTaskEntity> findByTaskTypeAndStatusIn(
            WorkerTaskType taskType, List<WorkerTaskStatus> statuses);

    List<WorkerTaskEntity> findByStatusAndApprovalExpiresAtBefore(
            WorkerTaskStatus status, Instant cutoff);

    List<WorkerTaskEntity> findAllByOrderByRequestedAtDesc();
}
