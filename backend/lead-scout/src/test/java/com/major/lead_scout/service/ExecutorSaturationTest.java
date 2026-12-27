package com.major.lead_scout.service;

import com.major.lead_scout.config.PipelineExecutorConfig;
import org.junit.jupiter.api.Test;
import org.springframework.dao.TransientDataAccessResourceException;

import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExecutorSaturationTest {
    @Test
    void ragDispatcherLeavesPendingJobQueuedWhenExecutorIsSaturated() throws Exception {
        RagIndexingQueueService queue = mock(RagIndexingQueueService.class);
        RagIndexingWorker worker = mock(RagIndexingWorker.class);
        CountDownLatch running = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ThreadPoolExecutor executor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(1));
        try {
            executor.execute(() -> {
                running.countDown();
                try {
                    release.await();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(running.await(2, TimeUnit.SECONDS));
            executor.execute(() -> {});
            when(queue.pendingJobIds()).thenReturn(List.of(42L));

            new RagIndexingDispatcher(queue, worker, executor).recoverInterruptedJobs();

            verify(worker, never()).process(42L);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void pipelineDispatcherLeavesQueuedRunWhenExecutorIsSaturated() throws Exception {
        PipelinePersistenceService persistence = mock(PipelinePersistenceService.class);
        PipelineService pipeline = mock(PipelineService.class);
        CountDownLatch running = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ThreadPoolExecutor executor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(1));
        try {
            executor.execute(() -> {
                running.countDown();
                try {
                    release.await();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(running.await(2, TimeUnit.SECONDS));
            executor.execute(() -> {});
            when(persistence.queuedRunIds()).thenReturn(List.of(84L));

            new PipelineQueueDispatcher(persistence, pipeline, executor).recoverInterruptedRuns();

            verify(pipeline, never()).process(84L);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void dispatchersWaitForStartupRecoveryAndRetryDatabaseReadsOnLaterPolls() {
        PipelinePersistenceService persistence = mock(PipelinePersistenceService.class);
        PipelineService pipeline = mock(PipelineService.class);
        ThreadPoolExecutor pipelineExecutor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(1));
        try {
            PipelineQueueDispatcher pipelineDispatcher =
                    new PipelineQueueDispatcher(persistence, pipeline, pipelineExecutor);

            pipelineDispatcher.dispatchQueued();
            verify(persistence, never()).queuedRunIds();

            when(persistence.queuedRunIds()).thenThrow(
                    new TransientDataAccessResourceException("temporary database failure"));
            pipelineDispatcher.recoverInterruptedRuns();
            pipelineDispatcher.dispatchQueued();
            verify(persistence, org.mockito.Mockito.times(2)).queuedRunIds();
        } finally {
            pipelineExecutor.shutdownNow();
        }

        RagIndexingQueueService queue = mock(RagIndexingQueueService.class);
        RagIndexingWorker worker = mock(RagIndexingWorker.class);
        ThreadPoolExecutor ragExecutor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(1));
        try {
            RagIndexingDispatcher ragDispatcher = new RagIndexingDispatcher(queue, worker, ragExecutor);

            ragDispatcher.dispatchPending();
            verify(queue, never()).pendingJobIds();

            when(queue.pendingJobIds()).thenThrow(
                    new TransientDataAccessResourceException("temporary database failure"));
            ragDispatcher.recoverInterruptedJobs();
            ragDispatcher.dispatchPending();
            verify(queue, org.mockito.Mockito.times(2)).pendingJobIds();
        } finally {
            ragExecutor.shutdownNow();
        }
    }

    @Test
    void startupRecoveryRetriesTransientFailuresAndStopsAtTheAttemptLimit() {
        PipelinePersistenceService persistence = mock(PipelinePersistenceService.class);
        PipelineService pipeline = mock(PipelineService.class);
        ThreadPoolExecutor pipelineExecutor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(1));
        try {
            doThrow(new TransientDataAccessResourceException("temporary database failure"))
                    .doNothing().when(persistence).requeueInterruptedRuns();

            new PipelineQueueDispatcher(persistence, pipeline, pipelineExecutor).recoverInterruptedRuns();

            verify(persistence, org.mockito.Mockito.times(2)).requeueInterruptedRuns();
        } finally {
            pipelineExecutor.shutdownNow();
        }

        RagIndexingQueueService queue = mock(RagIndexingQueueService.class);
        RagIndexingWorker worker = mock(RagIndexingWorker.class);
        ThreadPoolExecutor ragExecutor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(1));
        try {
            doThrow(new TransientDataAccessResourceException("database remains unavailable"))
                    .when(queue).recoverInterruptedJobs();
            RagIndexingDispatcher dispatcher = new RagIndexingDispatcher(queue, worker, ragExecutor);

            assertThrows(TransientDataAccessResourceException.class, dispatcher::recoverInterruptedJobs);
            dispatcher.dispatchPending();

            verify(queue, org.mockito.Mockito.times(3)).recoverInterruptedJobs();
            verify(queue, never()).pendingJobIds();
        } finally {
            ragExecutor.shutdownNow();
        }
    }

    @Test
    void executorConfigurationUsesBoundedQueuesAndGracefulShutdown() {
        PipelineExecutorConfig config = new PipelineExecutorConfig();
        ThreadPoolExecutor pipeline = config.pipelineExecutor(1, 2);
        ThreadPoolExecutor rag = config.ragIndexingExecutor(1, 2);
        ThreadPoolExecutor company = config.companyWorkExecutor(1, 2);
        try {
            assertTrue(pipeline.getQueue() instanceof ArrayBlockingQueue);
            assertTrue(rag.getQueue() instanceof ArrayBlockingQueue);
            assertTrue(company.getQueue() instanceof ArrayBlockingQueue);
        } finally {
            config.gracefulShutdown();
            assertTrue(pipeline.isShutdown());
            assertTrue(rag.isShutdown());
            assertTrue(company.isShutdown());
        }
    }
}
