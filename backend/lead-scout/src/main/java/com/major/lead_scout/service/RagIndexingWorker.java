package com.major.lead_scout.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class RagIndexingWorker {
    private static final Logger logger = LoggerFactory.getLogger(RagIndexingWorker.class);

    private final RagIndexingQueueService queue;
    private final RagService rag;

    public RagIndexingWorker(RagIndexingQueueService queue, RagService rag) {
        this.queue = queue;
        this.rag = rag;
    }

    public void process(Long jobId) {
        RagIndexingQueueService.ClaimedJob job = queue.claim(jobId);
        if (job == null) return;
        try {
            rag.indexCompany(job.company(), job.evidence());
            queue.complete(job.id());
        } catch (RuntimeException exception) {
            logger.atError()
                    .addKeyValue("event", "rag.indexing.failed")
                    .addKeyValue("jobId", job.id())
                    .addKeyValue("pipelineId", job.pipelineRunId())
                    .addKeyValue("companyId", job.company().getId())
                    .addKeyValue("companyDomain", job.company().getDomain())
                    .addKeyValue("attempt", job.attempt())
                    .addKeyValue("failureReason", PipelineFailureDiagnostics.safeMessage(exception))
                    .addKeyValue("sqlState", PipelineFailureDiagnostics.sqlState(exception))
                    .addKeyValue("constraintName", PipelineFailureDiagnostics.constraintName(exception))
                    .setCause(exception)
                    .log("Asynchronous RAG indexing attempt failed");
            queue.fail(job.id(), exception);
        }
    }
}
