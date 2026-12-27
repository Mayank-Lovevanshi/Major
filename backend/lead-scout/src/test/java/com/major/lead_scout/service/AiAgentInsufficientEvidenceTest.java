package com.major.lead_scout.service;

import com.major.lead_scout.entity.AppUser;
import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.LeadRecord;
import com.major.lead_scout.repository.AiAgentResultRepository;
import com.major.lead_scout.repository.LeadRepository;
import com.major.lead_scout.repository.OutreachDraftRepository;
import com.major.lead_scout.service.llm.LlmProviderRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiAgentInsufficientEvidenceTest {
    @Test
    void doesNotCallTheLlmWhenRetrievalHasNoRelevantEvidence() {
        RagService ragService = mock(RagService.class);
        AgentExecutionPersistenceService execution = mock(AgentExecutionPersistenceService.class);
        AiAgentResultRepository results = mock(AiAgentResultRepository.class);
        PromptTemplateService prompts = mock(PromptTemplateService.class);
        AiOutputValidator validator = new AiOutputValidator();
        LeadRepository leads = mock(LeadRepository.class);
        OutreachDraftRepository drafts = mock(OutreachDraftRepository.class);
        LlmProviderRegistry providers = mock(LlmProviderRegistry.class);
        AppUser owner = mock(AppUser.class);
        Company company = mock(Company.class);
        LeadRecord lead = mock(LeadRecord.class);
        when(leads.findOwnedWithCompanyByIdAndEmail(9L, "owner@example.test"))
                .thenReturn(Optional.of(lead));
        when(owner.getId()).thenReturn(1L);
        when(lead.getOwner()).thenReturn(owner);
        when(lead.getCompany()).thenReturn(company);
        when(lead.getId()).thenReturn(9L);
        when(execution.start(1L, "company-analysis", 9L)).thenReturn(11L);
        when(ragService.retrieve(company,
                "business summary industry products services challenges target market", 5))
                .thenReturn(List.of());

        AiAgentService service = new AiAgentService(ragService, execution, results, prompts, validator,
                leads, drafts, providers, "openai-compatible", "test-key", "", "test-model", 1000);

        assertThrows(InsufficientEvidenceException.class,
                () -> service.analyze("owner@example.test", 9L));
        verify(providers, never()).generateJson(anyString(), anyString(), anyString(), anyString(),
                anyString(), anyString(), eq(0.2), eq(1000));
    }
}
