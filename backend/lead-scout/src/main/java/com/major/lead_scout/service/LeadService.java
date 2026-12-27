package com.major.lead_scout.service;

import com.major.lead_scout.dto.ApiDtos.LeadResponse;
import com.major.lead_scout.dto.ApiDtos.LeadPageResponse;
import com.major.lead_scout.dto.ApiDtos.OutreachResponse;
import com.major.lead_scout.dto.ApiDtos.StatusRequest;
import com.major.lead_scout.dto.ApiDtos.QualificationContext;
import com.major.lead_scout.entity.LeadRecord;
import com.major.lead_scout.entity.OutreachDraft;
import com.major.lead_scout.repository.CompanyRepository;
import com.major.lead_scout.repository.LeadRepository;
import com.major.lead_scout.repository.OutreachDraftRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class LeadService {
    private final LeadRepository leads;
    private final CompanyRepository companies;
    private final OutreachDraftRepository drafts;
    private final PipelineService pipeline;
    private final AiAgentService aiAgents;
    private final AiWorkflowOrchestrator aiWorkflow;
    private final LeadQualificationService qualifications;

    public LeadService(LeadRepository leads, CompanyRepository companies, OutreachDraftRepository drafts,
                       PipelineService pipeline, AiAgentService aiAgents,
                       AiWorkflowOrchestrator aiWorkflow,
                       LeadQualificationService qualifications) {
        this.leads = leads;
        this.companies = companies;
        this.drafts = drafts;
        this.pipeline = pipeline;
        this.aiAgents = aiAgents;
        this.aiWorkflow = aiWorkflow;
        this.qualifications = qualifications;
    }

    @Transactional(readOnly = true)
    public List<LeadResponse> list(String ownerEmail) {
        return leads.findAllWithCompanyByOwnerEmail(ownerEmail).stream()
                .map(pipeline::map)
                .toList();
    }

    @Transactional(readOnly = true)
    public LeadPageResponse listPage(String ownerEmail, int page, int size, String query, String category) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Page must be non-negative and size must be between 1 and 100");
        }
        Page<LeadRecord> result = leads.findPageWithCompanyByOwnerEmail(ownerEmail,
                query == null ? "" : query.trim(),
                category == null || category.isBlank() ? "ALL" : category.trim().toUpperCase(),
                PageRequest.of(page, size));
        return new LeadPageResponse(result.getContent().stream().map(pipeline::map).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public LeadResponse detail(String ownerEmail, Long id) {
        return pipeline.map(ownedLead(ownerEmail, id));
    }

    @Transactional
    public LeadResponse updateStatus(String ownerEmail, Long id, StatusRequest request) {
        LeadRecord lead = ownedLead(ownerEmail, id);
        lead.setStatus(request.status().trim().toUpperCase());
        return pipeline.map(leads.save(lead));
    }

    @Transactional
    public OutreachResponse updateOutreach(String ownerEmail, Long id, OutreachResponse request) {
        LeadRecord lead = ownedLead(ownerEmail, id);
        OutreachDraft draft = drafts.findFirstByLeadOrderByCreatedAtDesc(lead)
                .orElseThrow(() -> new IllegalArgumentException("Outreach draft not found"));
        draft.setSubject(request.subject());
        draft.setBody(request.body());
        draft.setStatus(request.status() == null ? "DRAFT" : request.status().toUpperCase());
        OutreachDraft saved = drafts.save(draft);
        return new OutreachResponse(saved.getId(), saved.getSubject(),
                saved.getBody(), saved.getStatus());
    }

    @Transactional
    public AiAgentService.AnalysisResult analyze(String ownerEmail, Long id) {
        return aiAgents.analyze(ownerEmail, id);
    }

    @Transactional
    public AiAgentService.StrategyResult strategy(String ownerEmail, Long id) {
        return aiAgents.strategy(ownerEmail, id);
    }

    @Transactional
    public AiAgentService.OutreachResult generateOutreach(String ownerEmail, Long id) {
        return aiAgents.generateOutreach(ownerEmail, id);
    }

    @Transactional(readOnly = true)
    public List<AiAgentService.OutreachVersionResult> outreachVersions(String ownerEmail, Long id) {
        return aiAgents.outreachVersions(ownerEmail, id);
    }

    public AiWorkflowOrchestrator.WorkflowResult runAiWorkflow(String ownerEmail, Long id) {
        return aiWorkflow.run(ownerEmail, id);
    }

    @Transactional
    public LeadResponse requalify(String ownerEmail, Long id, QualificationContext context) {
        LeadRecord lead = ownedLead(ownerEmail, id);
        PipelineService.ResearchSnapshot research = pipeline.researchForLead(lead.getCompany().getSourceUrl());
        lead.getCompany().setScrapeResult(research.scrapingStatus(), research.scrapingError());
        companies.save(lead.getCompany());
        qualifications.requalify(ownerEmail, id, context, research.evidence(), research.failureReason());
        return detail(ownerEmail, id);
    }

    @Transactional(readOnly = true)
    public String exportCsv(String ownerEmail) {
        StringBuilder csv = new StringBuilder("company,domain,verified_industry,verified_location,"
                + "qualification_status,score,category,legacy_score,legacy_category,status,source\n");
        for (LeadRecord lead : leads.findAllWithCompanyByOwnerEmail(ownerEmail)) {
            var company = lead.getCompany();
            var qualification = qualifications.view(lead);
            csv.append(csv(company.getName())).append(',')
                    .append(csv(company.getDomain())).append(',')
                    .append(csv(qualification.verifiedIndustry())).append(',')
                    .append(csv(qualification.verifiedLocation())).append(',')
                    .append(csv(qualification.status())).append(',')
                    .append(qualification.score() == null ? "" : qualification.score()).append(',')
                    .append(csv(qualification.category())).append(',')
                    .append(qualification.legacyScore() == null ? "" : qualification.legacyScore()).append(',')
                    .append(csv(qualification.legacyCategory())).append(',')
                    .append(lead.getStatus()).append(',')
                    .append(csv(company.getSourceUrl())).append('\n');
        }
        return csv.toString();
    }

    private LeadRecord ownedLead(String ownerEmail, Long id) {
        return leads.findOwnedWithCompanyByIdAndEmail(id, ownerEmail)
                .orElseThrow(() -> new IllegalArgumentException("Lead not found"));
    }

    private String csv(String value) {
        if (value == null) return "";
        String escaped = value.replace("\"", "\"\"");
        return "\"" + escaped.replace("\r", "").replace("\n", " ") + "\"";
    }
}
