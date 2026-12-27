package com.major.lead_scout.service;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiWorkflowOrchestratorTest {
    @Test
    void runsAnalysisStrategyAndDraftGenerationSequentially() {
        AiAgentService aiAgents = mock(AiAgentService.class);
        AiAgentService.AnalysisResult analysis = new AiAgentService.AnalysisResult(
                "", "", List.of(), List.of(), "", "", List.of(), List.of(), List.of(), List.of(), 1);
        AiAgentService.StrategyResult strategy = new AiAgentService.StrategyResult(
                List.of(), "", List.of(), "", "", "", 0, List.of(), 1);
        AiAgentService.OutreachResult outreach = new AiAgentService.OutreachResult(
                10L, "Subject", "Body", "DRAFT", List.of(), 1);
        when(aiAgents.analyze("owner@example.com", 7L)).thenReturn(analysis);
        when(aiAgents.strategy("owner@example.com", 7L)).thenReturn(strategy);
        when(aiAgents.generateOutreach("owner@example.com", 7L, strategy)).thenReturn(outreach);

        var workflow = new AiWorkflowOrchestrator(aiAgents).run("owner@example.com", 7L);
        InOrder order = inOrder(aiAgents);

        order.verify(aiAgents).analyze("owner@example.com", 7L);
        order.verify(aiAgents).strategy("owner@example.com", 7L);
        order.verify(aiAgents).generateOutreach("owner@example.com", 7L, strategy);
        assertEquals("DRAFT_REQUIRES_HUMAN_APPROVAL", workflow.approvalStatus());
        assertEquals(outreach, workflow.outreach());
    }
}
