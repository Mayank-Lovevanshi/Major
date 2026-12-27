package com.major.lead_scout.service;

import org.springframework.stereotype.Service;

@Service
public class AiWorkflowOrchestrator {
    private final AiAgentService aiAgents;

    public AiWorkflowOrchestrator(AiAgentService aiAgents) {
        this.aiAgents = aiAgents;
    }

    public WorkflowResult run(String ownerEmail, Long leadId) {
        AiAgentService.AnalysisResult analysis = aiAgents.analyze(ownerEmail, leadId);
        AiAgentService.StrategyResult strategy = aiAgents.strategy(ownerEmail, leadId);
        AiAgentService.OutreachResult outreach =
                aiAgents.generateOutreach(ownerEmail, leadId, strategy);
        return new WorkflowResult(analysis, strategy, outreach, "DRAFT_REQUIRES_HUMAN_APPROVAL");
    }

    public record WorkflowResult(AiAgentService.AnalysisResult analysis,
                                 AiAgentService.StrategyResult strategy,
                                 AiAgentService.OutreachResult outreach,
                                 String approvalStatus) {}
}
