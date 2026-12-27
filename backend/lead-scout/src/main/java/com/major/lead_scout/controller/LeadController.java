package com.major.lead_scout.controller;

import com.major.lead_scout.dto.ApiDtos.LeadResponse;
import com.major.lead_scout.dto.ApiDtos.LeadPageResponse;
import com.major.lead_scout.dto.ApiDtos.OutreachResponse;
import com.major.lead_scout.dto.ApiDtos.StatusRequest;
import com.major.lead_scout.dto.ApiDtos.QualificationContext;
import com.major.lead_scout.service.AiAgentService;
import com.major.lead_scout.service.AiWorkflowOrchestrator;
import com.major.lead_scout.service.LeadService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/leads")
public class LeadController {
    private final LeadService leadService;

    public LeadController(LeadService leadService) {
        this.leadService = leadService;
    }

    @GetMapping
    public ResponseEntity<List<LeadResponse>> list(Authentication authentication) {
        return ResponseEntity.ok(leadService.list(authentication.getName()));
    }

    @GetMapping("/page")
    public ResponseEntity<LeadPageResponse> page(Authentication authentication,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "10") int size,
                                                  @RequestParam(defaultValue = "") String query,
                                                  @RequestParam(defaultValue = "ALL") String category) {
        return ResponseEntity.ok(leadService.listPage(authentication.getName(), page, size, query, category));
    }

    @GetMapping("/{id}")
    public ResponseEntity<LeadResponse> detail(Authentication authentication, @PathVariable Long id) {
        return ResponseEntity.ok(leadService.detail(authentication.getName(), id));
    }

    @PostMapping("/{id}/qualification")
    public ResponseEntity<LeadResponse> requalify(Authentication authentication, @PathVariable Long id,
                                                  @Valid @RequestBody(required = false)
                                                  QualificationContext request) {
        return ResponseEntity.ok(leadService.requalify(authentication.getName(), id, request));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<LeadResponse> status(Authentication authentication, @PathVariable Long id,
                                               @Valid @RequestBody StatusRequest request) {
        return ResponseEntity.ok(leadService.updateStatus(authentication.getName(), id, request));
    }

    @PatchMapping("/{id}/outreach")
    public ResponseEntity<OutreachResponse> outreach(Authentication authentication, @PathVariable Long id,
                                                     @RequestBody OutreachResponse request) {
        return ResponseEntity.ok(leadService.updateOutreach(authentication.getName(), id, request));
    }

    @PostMapping("/{id}/analysis")
    public ResponseEntity<AiAgentService.AnalysisResult> analysis(Authentication authentication,
                                                                  @PathVariable Long id) {
        return ResponseEntity.ok(leadService.analyze(authentication.getName(), id));
    }

    @PostMapping("/{id}/strategy")
    public ResponseEntity<AiAgentService.StrategyResult> strategy(Authentication authentication,
                                                                  @PathVariable Long id) {
        return ResponseEntity.ok(leadService.strategy(authentication.getName(), id));
    }

    @PostMapping("/{id}/outreach/generate")
    public ResponseEntity<AiAgentService.OutreachResult> generateOutreach(Authentication authentication,
                                                                           @PathVariable Long id) {
        return ResponseEntity.ok(leadService.generateOutreach(authentication.getName(), id));
    }

    @GetMapping("/{id}/outreach/versions")
    public ResponseEntity<List<AiAgentService.OutreachVersionResult>> outreachVersions(
            Authentication authentication, @PathVariable Long id) {
        return ResponseEntity.ok(leadService.outreachVersions(authentication.getName(), id));
    }

    @PostMapping("/{id}/ai-workflow")
    public ResponseEntity<AiWorkflowOrchestrator.WorkflowResult> runAiWorkflow(
            Authentication authentication, @PathVariable Long id) {
        return ResponseEntity.ok(leadService.runAiWorkflow(authentication.getName(), id));
    }

    @GetMapping("/export.csv")
    public ResponseEntity<String> export(Authentication authentication) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=leads.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(leadService.exportCsv(authentication.getName()));
    }
}
