package com.codesearch.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImpactAnalysisResult {
    private String prId;
    private List<ChangedFile> changedFiles;
    private List<AffectedNode> affectedNodes;
    private List<RiskPoint> riskPoints;
    private List<CallChain> affectedCallChains;
    private ImpactSummary summary;
    private Map<String, Object> graphData;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChangedFile {
        private String filePath;
        private String changeType;
        private int linesAdded;
        private int linesRemoved;
        private List<String> changedMethods;
        private List<String> changedClasses;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AffectedNode {
        private String nodeId;
        private String qualifiedName;
        private String name;
        private String type;
        private String filePath;
        private double impactScore;
        private String impactReason;
        private int distanceFromChange;
        private List<String> affectedBy;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RiskPoint {
        private String nodeId;
        private String qualifiedName;
        private String name;
        private String riskLevel;
        private String riskDescription;
        private double riskScore;
        private List<String> mitigationSuggestions;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CallChain {
        private List<CodeNode> nodes;
        private String chainType;
        private double impactScore;
        private String description;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ImpactSummary {
        private int totalChangedFiles;
        private int totalAffectedNodes;
        private int highRiskCount;
        private int mediumRiskCount;
        private int lowRiskCount;
        private List<String> keyRecommendations;
        private double overallRiskScore;
    }
}
