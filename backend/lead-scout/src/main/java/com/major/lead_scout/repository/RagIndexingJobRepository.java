package com.major.lead_scout.repository;

import com.major.lead_scout.entity.RagIndexingJob;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RagIndexingJobRepository extends JpaRepository<RagIndexingJob, Long> {
    Optional<RagIndexingJob> findByCompany_IdAndEmbeddingProfile(Long companyId, String embeddingProfile);

    List<RagIndexingJob> findByPipelineRunIdOrderByIdAsc(Long pipelineRunId);

    List<RagIndexingJob> findTop100ByStatusAndNextAttemptAtBeforeOrderByCreatedAtAsc(
            String status, Instant nextAttemptAt);

    List<RagIndexingJob> findTop100ByStatusAndUpdatedAtBeforeOrderByUpdatedAtAsc(
            String status, Instant updatedAt);

    List<RagIndexingJob> findTop100ByStatusOrderByUpdatedAtAsc(String status);

    List<RagIndexingJob> findTop100ByOwner_EmailIgnoreCaseOrderByUpdatedAtDesc(String ownerEmail);

    long countByOwner_Id(Long ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select job from RagIndexingJob job where job.id = :id")
    Optional<RagIndexingJob> findByIdForUpdate(@Param("id") Long id);
}
