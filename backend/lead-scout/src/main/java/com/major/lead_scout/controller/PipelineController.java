package com.major.lead_scout.controller;

import com.major.lead_scout.dto.ApiDtos.*;
import com.major.lead_scout.entity.PipelineLogLevel;
import com.major.lead_scout.service.PipelineLoggingService;
import com.major.lead_scout.service.PipelineService;
import com.major.lead_scout.service.RagIndexingQueueService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pipeline")
public class PipelineController {
    private final PipelineService pipeline;
    private final PipelineLoggingService pipelineLogging;
    private final RagIndexingQueueService ragIndexing;

    public PipelineController(PipelineService pipeline, PipelineLoggingService pipelineLogging,
                              RagIndexingQueueService ragIndexing) {
        this.pipeline = pipeline;
        this.pipelineLogging = pipelineLogging;
        this.ragIndexing = ragIndexing;
    }

    @PostMapping({"/runs", "/run"})
    public ResponseEntity<PipelineRunResponse> run(Authentication authentication,
                                                    @Valid @RequestBody SearchRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(pipeline.submit(authentication, request));
    }

    @GetMapping("/runs/{runId}")
    public ResponseEntity<PipelineRunResponse> status(Authentication authentication,
                                                       @PathVariable Long runId) {
        return ResponseEntity.ok(pipeline.status(authentication.getName(), runId));
    }

    @GetMapping("/runs")
    public ResponseEntity<List<PipelineRunSummaryResponse>> runs(Authentication authentication) {
        return ResponseEntity.ok(pipelineLogging.listRuns(authentication.getName()));
    }

    @GetMapping("/runs/{runId}/logs")
    public ResponseEntity<List<PipelineExecutionLogResponse>> logs(
            Authentication authentication,
            @PathVariable Long runId,
            @RequestParam(required = false) PipelineLogLevel level,
            @RequestParam(defaultValue = "100") int limit) {
        return ResponseEntity.ok(pipelineLogging.getLogs(
                authentication.getName(), runId, level, limit));
    }

    @GetMapping("/rag-indexing")
    public ResponseEntity<List<RagIndexingStatusResponse>> ragIndexing(Authentication authentication) {
        return ResponseEntity.ok(ragIndexing.listForOwner(authentication.getName()));
    }
}
