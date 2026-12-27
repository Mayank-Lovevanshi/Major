package com.major.lead_scout.service;

import com.major.lead_scout.entity.AppUser;
import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.LeadRecord;
import com.major.lead_scout.entity.PipelineMetrics;
import com.major.lead_scout.entity.SearchRun;
import com.major.lead_scout.repository.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PipelinePersistenceServiceTest {
    @Test
    void zeroSuccessfulQualificationsCannotCompleteSuccessfully() {
        SearchRun run = run();
        PipelinePersistenceService persistence = persistence(run);

        persistence.complete(1L, metrics(0, 1, 0));

        assertEquals("FAILED", run.getStatus());
        assertEquals("FAILED", run.getStage());
        assertEquals(0, run.getQualificationSuccessfulCount());
        assertEquals(1, run.getQualificationFailedCount());
    }

    @Test
    void successfulAndUnsuccessfulOutcomesAreReportedAsPartial() {
        SearchRun run = run();
        PipelinePersistenceService persistence = persistence(run);

        persistence.complete(1L, metrics(2, 1, 1));

        assertEquals("PARTIALLY_COMPLETED", run.getStatus());
        assertEquals("PARTIALLY_COMPLETED", run.getStage());
        assertEquals(2500L, run.getExecutionDurationMs());
    }

    @Test
    void fullySuccessfulQualificationOutcomesAreCompleted() {
        SearchRun run = run();
        PipelinePersistenceService persistence = persistence(run);

        persistence.complete(1L, metrics(3, 0, 0));

        assertEquals("COMPLETED", run.getStatus());
        assertEquals(3, run.getQualificationSuccessfulCount());
        assertEquals(2, run.getRagSkippedCount());
    }

    @Test
    void ragMetricsAreReconciledFromPersistedJobOutcomes() {
        SearchRun run = run();
        AppUserRepository users = mock(AppUserRepository.class);
        CompanyRepository companies = mock(CompanyRepository.class);
        LeadRepository leads = mock(LeadRepository.class);
        SearchRunRepository searchRuns = mock(SearchRunRepository.class);
        RagIndexingJobRepository ragJobs = mock(RagIndexingJobRepository.class);
        OutreachDraftRepository drafts = mock(OutreachDraftRepository.class);
        LeadQualificationService qualifications = mock(LeadQualificationService.class);
        when(searchRuns.findByIdForUpdate(1L)).thenReturn(Optional.of(run));

        com.major.lead_scout.entity.RagIndexingJob successful =
                new com.major.lead_scout.entity.RagIndexingJob(null, null, 1L, "profile", "one", "[]");
        successful.setStatus("COMPLETED");
        com.major.lead_scout.entity.RagIndexingJob failed =
                new com.major.lead_scout.entity.RagIndexingJob(null, null, 1L, "profile", "two", "[]");
        failed.setStatus("FAILED");
        com.major.lead_scout.entity.RagIndexingJob running =
                new com.major.lead_scout.entity.RagIndexingJob(null, null, 1L, "profile", "three", "[]");
        running.setStatus("RUNNING");
        when(ragJobs.findByPipelineRunIdOrderByIdAsc(1L))
                .thenReturn(List.of(successful, failed, running));

        PipelinePersistenceService persistence = new PipelinePersistenceService(
                users, companies, leads, searchRuns, ragJobs, drafts, qualifications);
        persistence.reconcileRagMetrics(1L);

        assertEquals(1, run.getRagSuccessfulCount());
        assertEquals(1, run.getRagFailedCount());
        assertEquals(1, run.getRagRunningCount());
        assertEquals("RUNNING", run.getRagIndexingStatus());
    }

    @Test
    void failedRunCancelsOnlyItsPendingRagJobs() {
        SearchRun run = run();
        SearchRunRepository searchRuns = mock(SearchRunRepository.class);
        RagIndexingJobRepository ragJobs = mock(RagIndexingJobRepository.class);
        when(searchRuns.findById(1L)).thenReturn(Optional.of(run));
        when(searchRuns.findByIdForUpdate(1L)).thenReturn(Optional.of(run));
        com.major.lead_scout.entity.RagIndexingJob pending =
                new com.major.lead_scout.entity.RagIndexingJob(null, null, 1L, "profile", "one", "[]");
        com.major.lead_scout.entity.RagIndexingJob active =
                new com.major.lead_scout.entity.RagIndexingJob(null, null, 1L, "profile", "two", "[]");
        active.setStatus("RUNNING");
        com.major.lead_scout.entity.RagIndexingJob otherRun =
                new com.major.lead_scout.entity.RagIndexingJob(null, null, 2L, "profile", "three", "[]");
        when(ragJobs.findByPipelineRunIdOrderByIdAsc(1L)).thenReturn(List.of(pending, active));

        PipelinePersistenceService persistence = new PipelinePersistenceService(
                mock(AppUserRepository.class), mock(CompanyRepository.class), mock(LeadRepository.class),
                searchRuns, ragJobs, mock(OutreachDraftRepository.class),
                mock(LeadQualificationService.class));
        persistence.complete(1L, metrics(0, 1, 0));

        assertEquals("CANCELLED", pending.getStatus());
        assertEquals("RUNNING", active.getStatus());
        assertEquals("PENDING", otherRun.getStatus());
        verify(ragJobs, times(2)).findByPipelineRunIdOrderByIdAsc(1L);
    }

    @Test
    void reusesExistingCompanyByNormalizedDomainAndPersistsOnlyExtractedCompanyMetadata() {
        SearchRun run = run();
        AppUser owner = run.getOwner();
        when(owner.getId()).thenReturn(7L);
        AppUserRepository users = mock(AppUserRepository.class);
        CompanyRepository companies = mock(CompanyRepository.class);
        LeadRepository leads = mock(LeadRepository.class);
        SearchRunRepository searchRuns = mock(SearchRunRepository.class);
        RagIndexingJobRepository ragJobs = mock(RagIndexingJobRepository.class);
        OutreachDraftRepository drafts = mock(OutreachDraftRepository.class);
        LeadQualificationService qualifications = mock(LeadQualificationService.class);
        Company existing = new Company(owner, "Old name", "www.nova.example");
        LeadRecord lead = new LeadRecord(owner, existing, 0, "UNCLASSIFIED");
        when(searchRuns.findWithOwnerById(1L)).thenReturn(Optional.of(run));
        when(users.findByIdForUpdate(7L)).thenReturn(Optional.of(owner));
        when(companies.findByOwnerAndDomainIgnoreCase(owner, "nova.example"))
                .thenReturn(Optional.of(existing));
        when(companies.save(existing)).thenReturn(existing);
        when(leads.findByOwnerAndCompany(owner, existing)).thenReturn(Optional.of(lead));
        when(leads.save(lead)).thenReturn(lead);
        when(drafts.findFirstByLeadOrderByCreatedAtDesc(lead)).thenReturn(Optional.of(mock(
                com.major.lead_scout.entity.OutreachDraft.class)));

        PipelinePersistenceService persistence = new PipelinePersistenceService(
                users, companies, leads, searchRuns, ragJobs, drafts, qualifications);
        PipelinePersistenceService.SavedResult saved = persistence.saveResult(1L, "Nova Systems",
                "https://www.nova.example/about", "SaaS", "Austin", null, null, List.of(),
                "SUCCESS", null);

        assertEquals(false, saved.newCompany());
        assertEquals("Nova Systems", existing.getName());
        assertEquals("nova.example", existing.getDomain());
        assertEquals("SaaS", existing.getIndustry());
        assertEquals("Austin", existing.getLocation());
        assertEquals("https://www.nova.example/about", existing.getSourceUrl());
        verify(companies).findByOwnerAndDomainIgnoreCase(owner, "nova.example");
    }

    private PipelinePersistenceService persistence(SearchRun run) {
        AppUserRepository users = mock(AppUserRepository.class);
        CompanyRepository companies = mock(CompanyRepository.class);
        LeadRepository leads = mock(LeadRepository.class);
        SearchRunRepository searchRuns = mock(SearchRunRepository.class);
        OutreachDraftRepository drafts = mock(OutreachDraftRepository.class);
        LeadQualificationService qualifications = mock(LeadQualificationService.class);
        when(searchRuns.findById(anyLong())).thenReturn(Optional.of(run));
        return new PipelinePersistenceService(users, companies, leads, searchRuns, drafts, qualifications);
    }

    private SearchRun run() {
        return new SearchRun(mock(AppUser.class), "query", null, null, null);
    }

    private PipelineMetrics metrics(int qualified, int failed, int insufficient) {
        return new PipelineMetrics(0, 1, 2, 3, 0, 0, 4, qualified, failed, 0,
                insufficient, 0, 0, 2, 0, 0, 2500);
    }
}
