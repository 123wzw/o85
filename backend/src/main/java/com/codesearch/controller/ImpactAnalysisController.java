package com.codesearch.controller;

import com.codesearch.model.ImpactAnalysisRequest;
import com.codesearch.model.ImpactAnalysisResult;
import com.codesearch.service.ImpactAnalysisService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/impact")
@RequiredArgsConstructor
public class ImpactAnalysisController {

    private final ImpactAnalysisService impactAnalysisService;

    @PostMapping("/analyze")
    public ResponseEntity<ImpactAnalysisResult> analyzeImpact(
            @RequestBody ImpactAnalysisRequest request) {
        log.info("Received impact analysis request for PR: {}", request.getPrTitle());
        try {
            ImpactAnalysisResult result = impactAnalysisService.analyzeImpact(request);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Impact analysis failed", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/quick")
    public ResponseEntity<Map<String, Object>> quickAnalyze(
            @RequestBody Map<String, Object> request) {
        @SuppressWarnings("unchecked")
        var changedFiles = (java.util.List<String>) request.getOrDefault("changedFiles",
                java.util.List.of());

        ImpactAnalysisRequest analysisRequest = ImpactAnalysisRequest.builder()
                .changedFiles(changedFiles)
                .repoUrl((String) request.get("repoUrl"))
                .prTitle((String) request.getOrDefault("prTitle", "Quick Analysis"))
                .build();

        try {
            ImpactAnalysisResult result = impactAnalysisService.analyzeImpact(analysisRequest);
            return ResponseEntity.ok(Map.of(
                    "riskPoints", result.getRiskPoints(),
                    "affectedCount", result.getSummary().getTotalAffectedNodes(),
                    "overallRisk", result.getSummary().getOverallRiskScore(),
                    "recommendations", result.getSummary().getKeyRecommendations(),
                    "graphData", result.getGraphData()
            ));
        } catch (Exception e) {
            log.error("Quick impact analysis failed", e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/risk-levels")
    public ResponseEntity<Map<String, Object>> getRiskLevels() {
        return ResponseEntity.ok(Map.of(
                "CRITICAL", Map.of(
                        "name", "严重",
                        "color", "#ef4444",
                        "threshold", 0.8
                ),
                "HIGH", Map.of(
                        "name", "高风险",
                        "color", "#f97316",
                        "threshold", 0.6
                ),
                "MEDIUM", Map.of(
                        "name", "中风险",
                        "color", "#eab308",
                        "threshold", 0.4
                ),
                "LOW", Map.of(
                        "name", "低风险",
                        "color", "#22c55e",
                        "threshold", 0.0
                ),
                "CHANGED", Map.of(
                        "name", "已变更",
                        "color", "#8b5cf6",
                        "threshold", 1.0
                )
        ));
    }
}
