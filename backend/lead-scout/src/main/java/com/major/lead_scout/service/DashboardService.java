package com.major.lead_scout.service;

import com.major.lead_scout.dto.ApiDtos.AgentExecutionResponse;
import com.major.lead_scout.dto.ApiDtos.DashboardCompanyResponse;
import com.major.lead_scout.dto.ApiDtos.DashboardLeadResponse;
import com.major.lead_scout.dto.ApiDtos.SearchRunResponse;
import com.major.lead_scout.entity.AgentExecutionLog;
import com.major.lead_scout.entity.AppUser;
import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.LeadQualification;
import com.major.lead_scout.entity.LeadRecord;
import com.major.lead_scout.entity.SearchRun;
import com.major.lead_scout.repository.AgentExecutionLogRepository;
import com.major.lead_scout.repository.AppUserRepository;
import com.major.lead_scout.repository.LeadRepository;
import com.major.lead_scout.repository.SearchRunRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class DashboardService {
    private final AppUserRepository users;
    private final LeadRepository leads;
    private final SearchRunRepository searchRuns;
    private final AgentExecutionLogRepository agentLogs;

    public DashboardService(AppUserRepository users, LeadRepository leads,
                            SearchRunRepository searchRuns, AgentExecutionLogRepository agentLogs) {
        this.users = users;
        this.leads = leads;
        this.searchRuns = searchRuns;
        this.agentLogs = agentLogs;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(String ownerEmail) {
        AppUser owner = users.findByEmailIgnoreCase(ownerEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        var allLeads = leads.findAllWithCompanyByOwnerEmail(ownerEmail);
        var qualifiedLeads = allLeads.stream()
                .filter(lead -> lead.getLatestQualification() != null
                        && "QUALIFIED".equals(lead.getLatestQualification().getStatus()))
                .toList();
        long hot = qualifiedLeads.stream().filter(lead -> "HOT".equals(lead.getLatestQualification().getCategory())).count();
        long warm = qualifiedLeads.stream().filter(lead -> "WARM".equals(lead.getLatestQualification().getCategory())).count();
        long cold = qualifiedLeads.stream().filter(lead -> "COLD".equals(lead.getLatestQualification().getCategory())).count();
        Map<String, Long> industries = qualifiedLeads.stream()
                .filter(lead -> lead.getLatestQualification().getVerifiedIndustry() != null)
                .collect(Collectors.groupingBy(lead -> lead.getLatestQualification().getVerifiedIndustry(),
                        Collectors.counting()));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalCompanies", allLeads.size());
        result.put("qualifiedLeads", qualifiedLeads.size());
        result.put("hotLeads", hot);
        result.put("warmLeads", warm);
        result.put("coldLeads", cold);
        result.put("averageScore", qualifiedLeads.isEmpty() ? 0 :
                qualifiedLeads.stream().mapToInt(lead -> lead.getLatestQualification().getScore()).average().orElse(0));
        result.put("industries", industries);
        result.put("recentSearches", searchRuns.findTop10ByOwnerOrderByCreatedAtDesc(owner).stream()
                .map(DashboardService::mapSearchRun)
                .toList());
        result.put("recentLeads", allLeads.stream().limit(5)
                .map(DashboardService::mapLead)
                .toList());
        result.put("agentExecutions", agentLogs.findTop50ByOwnerOrderByStartedAtDesc(owner).stream()
                .map(DashboardService::mapAgentExecution)
                .toList());
        return result;
    }

    private static DashboardLeadResponse mapLead(LeadRecord lead) {
        Company company = lead.getCompany();
        LeadQualification qualification = lead.getLatestQualification();
        DashboardCompanyResponse companyResponse = new DashboardCompanyResponse(
                company.getId(), company.getName(), company.getDomain(),
                qualification == null ? null : qualification.getVerifiedIndustry(),
                qualification == null ? null : qualification.getVerifiedLocation(),
                ResearchEvidence.isExtractionFailure(company.getDescription()) ? null : company.getDescription(),
                company.getServices(),
                company.getSourceUrl(), company.getCreatedAt());
        return new DashboardLeadResponse(lead.getId(), companyResponse,
                qualification == null ? null : qualification.getScore(),
                qualification == null ? null : qualification.getCategory(),
                lead.getStatus(), ResearchEvidence.isSourceOnlyPlaceholder(lead.getEvidence()) ? null : lead.getEvidence(),
                lead.getInsights(),
                lead.getCreatedAt(), lead.getUpdatedAt());
    }

    private static SearchRunResponse mapSearchRun(SearchRun searchRun) {
        return new SearchRunResponse(searchRun.getId(), searchRun.getCriteria(), searchRun.getStatus(),
                searchRun.getDiscoveredCount(), searchRun.getCreatedAt());
    }

    private static AgentExecutionResponse mapAgentExecution(AgentExecutionLog log) {
        return new AgentExecutionResponse(log.getId(), log.getAgentName(), log.getStatus(),
                log.getLeadId(), log.getMessage(), log.getStartedAt(), log.getCompletedAt());
    }
}
