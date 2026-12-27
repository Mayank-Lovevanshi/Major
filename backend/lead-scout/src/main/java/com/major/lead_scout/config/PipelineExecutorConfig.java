package com.major.lead_scout.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import jakarta.annotation.PreDestroy;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;

@Configuration
@EnableScheduling
public class PipelineExecutorConfig {
    private ThreadPoolExecutor pipelineExecutor;
    private ThreadPoolExecutor ragIndexingExecutor;
    private ThreadPoolExecutor companyWorkExecutor;

    @Bean(name = "pipelineExecutor", destroyMethod = "")
    public ThreadPoolExecutor pipelineExecutor(
            @Value("${leadscout.pipeline.worker-threads:2}") int workerThreads,
            @Value("${leadscout.pipeline.queue-capacity:50}") int queueCapacity) {
        if (workerThreads < 1 || queueCapacity < 1) {
            throw new IllegalArgumentException("Pipeline worker threads and queue capacity must be positive.");
        }
        pipelineExecutor = new ThreadPoolExecutor(workerThreads, workerThreads, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity), runnable -> {
                    Thread thread = new Thread(runnable);
                    thread.setName("leadscout-pipeline-" + thread.threadId());
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
        return pipelineExecutor;
    }

    @Bean(name = "ragIndexingExecutor", destroyMethod = "")
    public ThreadPoolExecutor ragIndexingExecutor(
            @Value("${leadscout.rag.indexing.worker-threads:2}") int workerThreads,
            @Value("${leadscout.rag.indexing.queue-capacity:50}") int queueCapacity) {
        if (workerThreads < 1 || queueCapacity < 1) {
            throw new IllegalArgumentException("RAG indexing workers and queue capacity must be positive.");
        }
        ragIndexingExecutor = new ThreadPoolExecutor(workerThreads, workerThreads, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity), runnable -> {
                    Thread thread = new Thread(runnable);
                    thread.setName("leadscout-rag-indexing-" + thread.threadId());
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
        return ragIndexingExecutor;
    }

    @Bean(name = "companyWorkExecutor", destroyMethod = "")
    public ThreadPoolExecutor companyWorkExecutor(
            @Value("${leadscout.pipeline.company-worker-threads:4}") int workerThreads,
            @Value("${leadscout.pipeline.company-queue-capacity:50}") int queueCapacity) {
        if (workerThreads < 1 || queueCapacity < 1) {
            throw new IllegalArgumentException("Company worker threads and queue capacity must be positive.");
        }
        companyWorkExecutor = new ThreadPoolExecutor(workerThreads, workerThreads, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity), runnable -> {
                    Thread thread = new Thread(runnable);
                    thread.setName("leadscout-company-work-" + thread.threadId());
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
        return companyWorkExecutor;
    }

    @PreDestroy
    public void gracefulShutdown() {
        shutdown(pipelineExecutor);
        shutdown(ragIndexingExecutor);
        shutdown(companyWorkExecutor);
    }

    private void shutdown(ExecutorService executor) {
        if (executor == null) return;
        executor.shutdown();
        try {
            if (!executor.awaitTermination(30, TimeUnit.SECONDS)) executor.shutdownNow();
        } catch (InterruptedException exception) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
