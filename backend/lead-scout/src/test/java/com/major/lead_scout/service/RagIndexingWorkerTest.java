package com.major.lead_scout.service;

import com.major.lead_scout.entity.Company;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RagIndexingWorkerTest {
    @Test
    void successfulIndexingRecordsCompletionForReconciliation() {
        RagIndexingQueueService queue = mock(RagIndexingQueueService.class);
        RagService rag = mock(RagService.class);
        Company company = mock(Company.class);
        when(queue.claim(9L)).thenReturn(new RagIndexingQueueService.ClaimedJob(
                9L, 101L, company, List.of(), 1));

        new RagIndexingWorker(queue, rag).process(9L);

        verify(rag).indexCompany(company, List.of());
        verify(queue).complete(9L);
    }
    @Test
    void recordsProviderFailureForBoundedRetryInsteadOfDroppingTheJob() {
        RagIndexingQueueService queue = mock(RagIndexingQueueService.class);
        RagService rag = mock(RagService.class);
        Company company = mock(Company.class);
        when(queue.claim(9L)).thenReturn(new RagIndexingQueueService.ClaimedJob(
                9L, 101L, company, List.of(), 1));
        RuntimeException failure = new IllegalStateException("Embedding provider returned HTTP 503");
        doThrow(failure).when(rag).indexCompany(company, List.of());

        new RagIndexingWorker(queue, rag).process(9L);

        verify(queue).fail(eq(9L), any(RuntimeException.class));
    }
}
