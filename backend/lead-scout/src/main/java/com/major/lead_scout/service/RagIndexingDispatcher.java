package com.major.lead_scout.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;

@Component
public class RagIndexingDispatcher {
    private static final Logger logger = LoggerFactory.getLogger(RagIndexingDispatcher.class);

    private final RagIndexingQueueService queue;
    private final RagIndexingWorker worker;
    private final ThreadPoolExecutor executor;
    private final Set<Long> submitted = ConcurrentHashMap.newKeySet();
    private volatile boolean ready;

    public RagIndexingDispatcher(RagIndexingQueueService queue, RagIndexingWorker worker,
                                 @Qualifier("ragIndexingExecutor") ThreadPoolExecutor ragIndexingExecutor) {
        this.queue = queue;
        this.worker = worker;
        this.executor = ragIndexingExecutor;
    }

    @Scheduled(fixedDelayString = "${leadscout.rag.indexing.poll-interval-ms:1000}")
    public void dispatchPending() {
        if (!ready) return;
        final List<Long> pendingJobIds;
        try {
            queue.recoverStaleJobs();
            pendingJobIds = queue.pendingJobIds();
        } catch (TransientDataAccessException | RecoverableDataAccessException exception) {
            logger.warn("Could not load pending RAG indexing jobs; retrying on the next poll", exception);
            return;
        }
        for (Long jobId : pendingJobIds) {
            if (!submitted.add(jobId)) continue;
            try {
                executor.execute(() -> {
                    try {
                        worker.process(jobId);
                    } finally {
                        submitted.remove(jobId);
                    }
                });
            } catch (RejectedExecutionException exception) {
                submitted.remove(jobId);
                logger.warn("RAG indexing executor is full; job {} remains pending", jobId);
                return;
            }
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterruptedJobs() {
        recoverInterruptedJobsWithRetry();
        ready = true;
        dispatchPending();
    }

    private void recoverInterruptedJobsWithRetry() {
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                queue.recoverInterruptedJobs();
                return;
            } catch (TransientDataAccessException | RecoverableDataAccessException exception) {
                if (attempt == 3) throw exception;
                logger.warn("RAG startup recovery failed on attempt {}/3; retrying",
                        attempt, exception);
                try {
                    Thread.sleep(100L * attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("RAG startup recovery was interrupted", interrupted);
                }
            }
        }
    }
}
