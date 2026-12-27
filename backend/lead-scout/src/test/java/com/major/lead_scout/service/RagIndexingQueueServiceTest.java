package com.major.lead_scout.service;

import com.major.lead_scout.entity.AppUser;
import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.RagIndexingJob;
import com.major.lead_scout.repository.CompanyRepository;
import com.major.lead_scout.repository.RagIndexingJobRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.time.Instant;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RagIndexingQueueServiceTest {
    @Test
    void transientFailuresAreScheduledForRetryWithinTheAttemptLimit() {
        RagIndexingJob job = job(1);
        RagIndexingJobRepository jobs = mock(RagIndexingJobRepository.class);
        when(jobs.findByIdForUpdate(1L)).thenReturn(Optional.of(job));
        RagIndexingQueueService queue = queue(jobs, 3);

        queue.fail(1L, new IllegalStateException("Embedding provider returned HTTP 503"));

        assertEquals("PENDING", job.getStatus());
        assertEquals(1, job.getAttempts());
        assertEquals("Embedding provider returned HTTP 503", job.getLastError());
    }

    @Test
    void permanentFailuresAndExhaustedAttemptsBecomeObservableFailedJobs() {
        RagIndexingJob permanent = job(1);
        RagIndexingJobRepository permanentJobs = mock(RagIndexingJobRepository.class);
        when(permanentJobs.findByIdForUpdate(1L)).thenReturn(Optional.of(permanent));
        queue(permanentJobs, 3).fail(1L, new IllegalArgumentException("Invalid vector dimensions"));
        assertEquals("FAILED", permanent.getStatus());

        RagIndexingJob exhausted = job(3);
        RagIndexingJobRepository exhaustedJobs = mock(RagIndexingJobRepository.class);
        when(exhaustedJobs.findByIdForUpdate(1L)).thenReturn(Optional.of(exhausted));
        queue(exhaustedJobs, 3).fail(1L, new IllegalStateException("HTTP 503"));
        assertEquals("FAILED", exhausted.getStatus());
    }

    @Test
    void staleRunningJobsAreRequeuedOrFailedAccordingToTheAttemptLimit() {
        RagIndexingJob retryable = job(1);
        retryable.setUpdatedAt(Instant.now().minus(Duration.ofHours(1)));
        RagIndexingJob exhausted = job(3);
        exhausted.setUpdatedAt(Instant.now().minus(Duration.ofHours(1)));
        RagIndexingJobRepository jobs = mock(RagIndexingJobRepository.class);
        when(jobs.findTop100ByStatusAndUpdatedAtBeforeOrderByUpdatedAtAsc(
                eq("RUNNING"), any(Instant.class))).thenReturn(List.of(retryable, exhausted));

        int recovered = queue(jobs, 3).recoverStaleJobs();

        assertEquals(2, recovered);
        assertEquals("PENDING", retryable.getStatus());
        assertEquals("FAILED", exhausted.getStatus());
    }

    @Test
    void duplicateCompletionAndFailureNotificationsAreIdempotent() {
        RagIndexingJob job = job(1);
        job.setStatus("RUNNING");
        RagIndexingJobRepository jobs = mock(RagIndexingJobRepository.class);
        when(jobs.findByIdForUpdate(1L)).thenReturn(Optional.of(job));
        RagIndexingQueueService queue = queue(jobs, 3);

        queue.complete(1L);
        queue.complete(1L);
        queue.fail(1L, new IllegalStateException("HTTP 503"));

        assertEquals("COMPLETED", job.getStatus());
    }

    @Test
    void interruptedRunningJobsRecoverAtApplicationRestart() {
        RagIndexingJob interrupted = job(1);
        interrupted.setStatus("RUNNING");
        RagIndexingJobRepository jobs = mock(RagIndexingJobRepository.class);
        when(jobs.findTop100ByStatusOrderByUpdatedAtAsc("RUNNING"))
                .thenReturn(List.of(interrupted));

        int recovered = queue(jobs, 3).recoverInterruptedJobs();

        assertEquals(1, recovered);
        assertEquals("PENDING", interrupted.getStatus());
        assertEquals("Indexing interrupted by application restart.", interrupted.getLastError());
    }

    @Test
    void workerCancelsPendingJobForFailedRunWithoutEmbeddingCompanyData() {
        RagIndexingJob job = new RagIndexingJob(mock(AppUser.class), mock(Company.class),
                42L, "profile", "fingerprint", "[]");
        CompanyRepository companies = mock(CompanyRepository.class);
        RagIndexingJobRepository jobs = mock(RagIndexingJobRepository.class);
        PipelinePersistenceService persistence = mock(PipelinePersistenceService.class);
        RagService rag = mock(RagService.class);
        when(jobs.findByIdForUpdate(1L)).thenReturn(Optional.of(job));
        when(persistence.isRunEligibleForRag(42L)).thenReturn(false);
        RagIndexingQueueService queue = new RagIndexingQueueService(companies, jobs, rag,
                persistence, 3, 0, 60_000);

        new RagIndexingWorker(queue, rag).process(1L);

        assertEquals("CANCELLED", job.getStatus());
        verify(companies, never()).findWithOwnerById(any());
        verifyNoInteractions(rag);
    }

    private RagIndexingQueueService queue(RagIndexingJobRepository jobs, int maxAttempts) {
        return new RagIndexingQueueService(mock(CompanyRepository.class), jobs, mock(RagService.class),
                maxAttempts, 0, 60_000);
    }

    private RagIndexingJob job(int attempts) {
        RagIndexingJob job = new RagIndexingJob(mock(AppUser.class), mock(Company.class),
                null, "profile", "fingerprint", "[]");
        job.setAttempts(attempts);
        job.setStatus("RUNNING");
        return job;
    }
}
