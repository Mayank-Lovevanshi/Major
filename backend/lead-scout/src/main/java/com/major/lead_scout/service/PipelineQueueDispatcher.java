package com.major.lead_scout.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;

@Component
public class PipelineQueueDispatcher {
    private static final Logger logger = LoggerFactory.getLogger(PipelineQueueDispatcher.class);

    private final PipelinePersistenceService persistence;
    private final PipelineService pipeline;
    private final ThreadPoolExecutor executor;
    private final Set<Long> submitted = ConcurrentHashMap.newKeySet();
    private volatile boolean ready;

    public PipelineQueueDispatcher(PipelinePersistenceService persistence, PipelineService pipeline,
                                   @Qualifier("pipelineExecutor") ThreadPoolExecutor pipelineExecutor) {
        this.persistence = persistence;
        this.pipeline = pipeline;
        this.executor = pipelineExecutor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterruptedRuns() {
        recoverInterruptedRunsWithRetry();
        ready = true;
        dispatchQueued();
    }

    @Scheduled(fixedDelayString = "${leadscout.pipeline.poll-interval-ms:1000}")
    public void dispatchQueued() {
        if (!ready) return;
        final List<Long> queuedRunIds;
        try {
            queuedRunIds = persistence.queuedRunIds();
        } catch (TransientDataAccessException | RecoverableDataAccessException exception) {
            logger.warn("Could not read queued pipeline runs; retrying on the next poll", exception);
            return;
        }
        for (Long runId : queuedRunIds) {
            if (!submitted.add(runId)) continue;
            try {
                executor.execute(() -> {
                    try {
                        pipeline.process(runId);
                    } finally {
                        submitted.remove(runId);
                    }
                });
            } catch (RejectedExecutionException exception) {
                submitted.remove(runId);
                logger.warn("Pipeline executor is full; search run {} remains queued", runId);
                return;
            }
        }
    }

    private void recoverInterruptedRunsWithRetry() {
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                persistence.requeueInterruptedRuns();
                return;
            } catch (TransientDataAccessException | RecoverableDataAccessException exception) {
                if (attempt == 3) throw exception;
                logger.warn("Pipeline startup recovery failed on attempt {}/3; retrying",
                        attempt, exception);
                try {
                    Thread.sleep(100L * attempt);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Pipeline startup recovery was interrupted", interrupted);
                }
            }
        }
    }
}
