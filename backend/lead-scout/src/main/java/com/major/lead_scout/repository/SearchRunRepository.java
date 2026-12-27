package com.major.lead_scout.repository;

import com.major.lead_scout.entity.AppUser;
import com.major.lead_scout.entity.SearchRun;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface SearchRunRepository extends JpaRepository<SearchRun, Long> {
    List<SearchRun> findTop10ByOwnerOrderByCreatedAtDesc(AppUser owner);
    List<SearchRun> findTop25ByOwnerEmailIgnoreCaseOrderByCreatedAtDesc(String email);
    List<SearchRun> findTop25ByStatusOrderByCreatedAtAsc(String status);
    Optional<SearchRun> findByIdAndOwnerEmailIgnoreCase(Long id, String email);

    @EntityGraph(attributePaths = "owner")
    @Query("select run from SearchRun run where run.id = :id")
    Optional<SearchRun> findWithOwnerById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select run from SearchRun run where run.id = :id")
    Optional<SearchRun> findByIdForUpdate(@Param("id") Long id);

    @Modifying
    @Transactional
    @Query("update SearchRun run set run.status = 'RUNNING', run.stage = 'DISCOVERY', "
            + "run.processedCount = 0, run.discoveredCount = 0, run.errorMessage = null "
            + "where run.id = :id and run.status = 'QUEUED'")
    int claimQueuedRun(@Param("id") Long id);

    @Modifying
    @Transactional
    @Query("update SearchRun run set run.status = 'QUEUED' where run.status = 'RUNNING'")
    int requeueInterruptedRuns();
}
