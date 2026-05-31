package com.codesearch.service;

import com.codesearch.model.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.neo4j.driver.Driver;
import org.neo4j.driver.Record;
import org.neo4j.driver.Result;
import org.neo4j.driver.Session;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ImpactAnalysisService {

    private final Driver neo4jDriver;
    private final Neo4jService neo4jService;
    private final GitScannerService gitScannerService;

    public ImpactAnalysisResult analyzeImpact(ImpactAnalysisRequest request) {
        log.info("Starting impact analysis for PR: {}", request.getPrTitle());

        List<ImpactAnalysisResult.ChangedFile> changedFiles = analyzeChangedFiles(request);

        Set<String> changedNodes = identifyChangedNodes(changedFiles);

        Map<String, ImpactAnalysisResult.AffectedNode> affectedNodes =
                traceDownstreamImpact(changedNodes, request.getRepository());

        List<ImpactAnalysisResult.RiskPoint> riskPoints = assessRisks(affectedNodes, changedFiles);

        List<ImpactAnalysisResult.CallChain> callChains = extractCriticalCallChains(
                changedNodes, new HashSet<>(affectedNodes.keySet())
        );

        ImpactAnalysisResult.ImpactSummary summary = buildSummary(
                changedFiles, affectedNodes, riskPoints
        );

        Map<String, Object> graphData = buildImpactGraph(
                changedNodes,
                affectedNodes.values().stream()
                        .map(ImpactAnalysisResult.AffectedNode::getNodeId)
                        .collect(Collectors.toSet()),
                riskPoints
        );

        return ImpactAnalysisResult.builder()
                .prId(UUID.randomUUID().toString())
                .changedFiles(changedFiles)
                .affectedNodes(new ArrayList<>(affectedNodes.values()))
                .riskPoints(riskPoints)
                .affectedCallChains(callChains)
                .summary(summary)
                .graphData(graphData)
                .build();
    }

    private List<ImpactAnalysisResult.ChangedFile> analyzeChangedFiles(ImpactAnalysisRequest request) {
        List<ImpactAnalysisResult.ChangedFile> result = new ArrayList<>();

        if (request.getChangedFiles() == null || request.getChangedFiles().isEmpty()) {
            return result;
        }

        for (String filePath : request.getChangedFiles()) {
            ImpactAnalysisResult.ChangedFile.ChangedFileBuilder fileBuilder =
                    ImpactAnalysisResult.ChangedFile.builder()
                            .filePath(filePath)
                            .changeType(detectChangeType(filePath));

            Set<String> changedClasses = new HashSet<>();
            Set<String> changedMethods = new HashSet<>();

            try (Session session = neo4jDriver.session()) {
                Result classResult = session.run(
                        "MATCH (n:CodeNode) WHERE n.filePath = $filePath AND (n:Class OR n:Interface) " +
                                "RETURN n.qualifiedName as qualifiedName, n.name as name",
                        Map.of("filePath", filePath)
                );
                while (classResult.hasNext()) {
                    Record r = classResult.next();
                    changedClasses.add(r.get("qualifiedName").asString(""));
                }

                Result methodResult = session.run(
                        "MATCH (n:CodeNode) WHERE n.filePath = $filePath AND n:Method " +
                                "RETURN n.qualifiedName as qualifiedName, n.name as name",
                        Map.of("filePath", filePath)
                );
                while (methodResult.hasNext()) {
                    Record r = methodResult.next();
                    changedMethods.add(r.get("qualifiedName").asString(""));
                }
            }

            fileBuilder.changedClasses(new ArrayList<>(changedClasses))
                    .changedMethods(new ArrayList<>(changedMethods));

            result.add(fileBuilder.build());
        }

        return result;
    }

    private String detectChangeType(String filePath) {
        if (filePath.contains("Controller") || filePath.contains("controller")) {
            return "API_LAYER";
        } else if (filePath.contains("Service") || filePath.contains("service")) {
            return "SERVICE_LAYER";
        } else if (filePath.contains("Repository") || filePath.contains("repository")
                || filePath.contains("Mapper") || filePath.contains("Dao")) {
            return "DATA_LAYER";
        } else if (filePath.contains("Entity") || filePath.contains("entity")
                || filePath.contains("DTO") || filePath.contains("dto")) {
            return "DATA_MODEL";
        } else if (filePath.contains("Config") || filePath.contains("config")) {
            return "CONFIGURATION";
        } else if (filePath.contains("Util") || filePath.contains("util")
                || filePath.contains("Helper") || filePath.contains("Common")) {
            return "UTILITY";
        }
        return "OTHER";
    }

    private Set<String> identifyChangedNodes(List<ImpactAnalysisResult.ChangedFile> changedFiles) {
        Set<String> changedNodes = new HashSet<>();

        for (ImpactAnalysisResult.ChangedFile file : changedFiles) {
            if (file.getChangedMethods() != null) {
                changedNodes.addAll(file.getChangedMethods());
            }
            if (file.getChangedClasses() != null) {
                changedNodes.addAll(file.getChangedClasses());
            }
        }

        return changedNodes;
    }

    private Map<String, ImpactAnalysisResult.AffectedNode> traceDownstreamImpact(
            Set<String> changedNodes, String repository) {

        Map<String, ImpactAnalysisResult.AffectedNode> affected = new LinkedHashMap<>();

        try (Session session = neo4jDriver.session()) {
            for (String changedNode : changedNodes) {
                Result result = session.run(
                        "MATCH path = (changed:CodeNode {qualifiedName: $changedQName}) " +
                                "-[:CALLS|CONTAINS*1..6]->(affected:CodeNode) " +
                                "WHERE affected IS NOT NULL " +
                                "RETURN affected.qualifiedName as qName, " +
                                "affected.id as nodeId, " +
                                "affected.name as name, " +
                                "affected.type as type, " +
                                "affected.filePath as filePath, " +
                                "length(path) as distance " +
                                "ORDER BY distance ASC",
                        Map.of("changedQName", changedNode)
                );

                while (result.hasNext()) {
                    Record r = result.next();
                    String qName = r.get("qName").asString("");
                    if (qName.isEmpty()) continue;

                    int distance = r.get("distance").asInt(1);
                    double impactScore = calculateImpactScore(distance, qName);

                    affected.merge(qName,
                            ImpactAnalysisResult.AffectedNode.builder()
                                    .nodeId(r.get("nodeId").asString(""))
                                    .qualifiedName(qName)
                                    .name(r.get("name").asString(""))
                                    .type(r.get("type").asString(""))
                                    .filePath(r.get("filePath").asString(""))
                                    .impactScore(impactScore)
                                    .distanceFromChange(distance)
                                    .impactReason("下游调用链影响")
                                    .affectedBy(new ArrayList<>(List.of(changedNode)))
                                    .build(),
                            (existing, newNode) -> {
                                double minDistance = Math.min(
                                        existing.getDistanceFromChange(),
                                        newNode.getDistanceFromChange()
                                );
                                double combinedScore = Math.max(
                                        existing.getImpactScore(),
                                        newNode.getImpactScore()
                                );
                                List<String> affectedBy = new ArrayList<>(existing.getAffectedBy());
                                if (!affectedBy.contains(changedNode)) {
                                    affectedBy.add(changedNode);
                                }
                                existing.setDistanceFromChange((int) minDistance);
                                existing.setImpactScore(combinedScore);
                                existing.setAffectedBy(affectedBy);
                                existing.setImpactReason("受 " + affectedBy.size() + " 个变更节点影响");
                                return existing;
                            }
                    );
                }
            }
        }

        return affected;
    }

    private double calculateImpactScore(int distance, String qualifiedName) {
        double baseScore = 1.0 / (distance + 1);

        if (qualifiedName.contains("Controller") || qualifiedName.contains("controller")) {
            baseScore *= 1.5;
        } else if (qualifiedName.contains("Service") || qualifiedName.contains("service")) {
            baseScore *= 1.2;
        } else if (qualifiedName.contains("pay") || qualifiedName.contains("Pay")
                || qualifiedName.contains("payment") || qualifiedName.contains("Payment")) {
            baseScore *= 2.0;
        } else if (qualifiedName.contains("auth") || qualifiedName.contains("Auth")
                || qualifiedName.contains("login") || qualifiedName.contains("Login")) {
            baseScore *= 1.8;
        }

        return Math.min(baseScore, 1.0);
    }

    private List<ImpactAnalysisResult.RiskPoint> assessRisks(
            Map<String, ImpactAnalysisResult.AffectedNode> affectedNodes,
            List<ImpactAnalysisResult.ChangedFile> changedFiles) {

        List<ImpactAnalysisResult.RiskPoint> riskPoints = new ArrayList<>();

        for (ImpactAnalysisResult.AffectedNode node : affectedNodes.values()) {
            String qName = node.getQualifiedName();
            double riskScore = node.getImpactScore();
            String riskLevel;
            String description;
            List<String> suggestions = new ArrayList<>();

            boolean isPaymentRelated = qName.toLowerCase().contains("pay") || qName.toLowerCase().contains("支付");
            boolean isAuthRelated = qName.toLowerCase().contains("auth")
                    || qName.toLowerCase().contains("login")
                    || qName.toLowerCase().contains("security");
            boolean isDatabaseRelated = qName.toLowerCase().contains("repository")
                    || qName.toLowerCase().contains("mapper")
                    || qName.toLowerCase().contains("dao");
            boolean isController = qName.toLowerCase().contains("controller")
                    || qName.toLowerCase().contains("api");

            if (isPaymentRelated) {
                riskScore *= 2.5;
                riskLevel = "CRITICAL";
                description = "支付相关模块变更，需重点测试资金流向";
                suggestions.add("建议进行支付链路完整回归测试");
                suggestions.add("建议验证订单状态流转");
                suggestions.add("建议进行对账校验");
            } else if (isAuthRelated) {
                riskScore *= 2.0;
                riskLevel = "HIGH";
                description = "认证授权模块变更，可能影响权限控制";
                suggestions.add("建议验证各角色权限是否正常");
                suggestions.add("建议测试登录/登出流程");
                suggestions.add("建议检查Token有效性");
            } else if (isController && node.getDistanceFromChange() <= 2) {
                riskScore *= 1.5;
                riskLevel = "HIGH";
                description = "API接口变更，可能影响前端调用";
                suggestions.add("建议检查API接口兼容性");
                suggestions.add("建议验证前端调用是否正常");
                suggestions.add("建议更新API文档");
            } else if (isDatabaseRelated) {
                riskScore *= 1.3;
                riskLevel = "MEDIUM";
                description = "数据访问层变更，可能影响数据一致性";
                suggestions.add("建议验证数据查询正确性");
                suggestions.add("建议检查SQL性能");
                suggestions.add("建议进行数据库回归测试");
            } else if (riskScore >= 0.6) {
                riskLevel = "MEDIUM";
                description = "核心业务模块受影响";
                suggestions.add("建议进行模块功能测试");
                suggestions.add("建议关注异常日志");
            } else if (riskScore >= 0.3) {
                riskLevel = "LOW";
                description = "间接影响，风险较低";
                suggestions.add("建议进行冒烟测试");
            } else {
                riskLevel = "LOW";
                description = "远端影响，基本无风险";
                suggestions.add("可关注相关模块状态");
            }

            if (riskScore >= 0.2) {
                riskPoints.add(ImpactAnalysisResult.RiskPoint.builder()
                        .nodeId(node.getNodeId())
                        .qualifiedName(node.getQualifiedName())
                        .name(node.getName())
                        .riskLevel(riskLevel)
                        .riskDescription(description)
                        .riskScore(Math.min(riskScore, 1.0))
                        .mitigationSuggestions(suggestions)
                        .build());
            }
        }

        riskPoints.sort((a, b) -> Double.compare(b.getRiskScore(), a.getRiskScore()));
        return riskPoints;
    }

    private List<ImpactAnalysisResult.CallChain> extractCriticalCallChains(
            Set<String> changedNodes, Set<String> affectedNodeIds) {

        List<ImpactAnalysisResult.CallChain> chains = new ArrayList<>();

        try (Session session = neo4jDriver.session()) {
            for (String changedNode : changedNodes) {
                Result result = session.run(
                        "MATCH path = (start:CodeNode {qualifiedName: $startQName}) " +
                                "-[:CALLS*1..4]->(end:CodeNode) " +
                                "WHERE end.qualifiedName IN $affectedNodes " +
                                "AND length(path) >= 2 " +
                                "RETURN nodes(path) as nodes, length(path) as len " +
                                "ORDER BY len DESC " +
                                "LIMIT 5",
                        Map.of(
                                "startQName", changedNode,
                                "affectedNodes", new ArrayList<>(affectedNodeIds)
                        )
                );

                while (result.hasNext()) {
                    Record r = result.next();
                    var pathNodes = r.get("nodes").asList(org.neo4j.driver.types.Node.class::cast);

                    if (pathNodes.size() >= 2) {
                        List<CodeNode> codeNodes = pathNodes.stream()
                                .map(n -> CodeNode.builder()
                                        .id(n.get("id").asString(""))
                                        .name(n.get("name").asString(""))
                                        .qualifiedName(n.get("qualifiedName").asString(""))
                                        .type(n.get("type").asString(""))
                                        .filePath(n.get("filePath").asString(""))
                                        .build())
                                .collect(Collectors.toList());

                        chains.add(ImpactAnalysisResult.CallChain.builder()
                                .nodes(codeNodes)
                                .chainType("CALL_CHAIN")
                                .impactScore(1.0 / (codeNodes.size() - 1))
                                .description(String.format("%s → %s",
                                        codeNodes.get(0).getName(),
                                        codeNodes.get(codeNodes.size() - 1).getName()))
                                .build());
                    }
                }
            }
        }

        return chains.stream().limit(10).collect(Collectors.toList());
    }

    private ImpactAnalysisResult.ImpactSummary buildSummary(
            List<ImpactAnalysisResult.ChangedFile> changedFiles,
            Map<String, ImpactAnalysisResult.AffectedNode> affectedNodes,
            List<ImpactAnalysisResult.RiskPoint> riskPoints) {

        int highRisk = 0, mediumRisk = 0, lowRisk = 0;
        double totalRisk = 0;

        for (ImpactAnalysisResult.RiskPoint rp : riskPoints) {
            totalRisk += rp.getRiskScore();
            switch (rp.getRiskLevel()) {
                case "CRITICAL", "HIGH" -> highRisk++;
                case "MEDIUM" -> mediumRisk++;
                case "LOW" -> lowRisk++;
            }
        }

        List<String> recommendations = new ArrayList<>();
        if (highRisk > 0) {
            recommendations.add("⚠️ 存在高风险点，建议进行完整回归测试");
        }
        if (mediumRisk > 0) {
            recommendations.add("建议对中等风险模块进行针对性测试");
        }
        if (changedFiles.size() > 5) {
            recommendations.add("变更文件较多，建议分批验证");
        }
        if (recommendations.isEmpty()) {
            recommendations.add("变更影响可控，可进行常规测试");
        }

        double overallRisk = riskPoints.isEmpty() ? 0 : totalRisk / riskPoints.size();

        return ImpactAnalysisResult.ImpactSummary.builder()
                .totalChangedFiles(changedFiles.size())
                .totalAffectedNodes(affectedNodes.size())
                .highRiskCount(highRisk)
                .mediumRiskCount(mediumRisk)
                .lowRiskCount(lowRisk)
                .keyRecommendations(recommendations)
                .overallRiskScore(overallRisk)
                .build();
    }

    private Map<String, Object> buildImpactGraph(
            Set<String> changedNodes,
            Set<String> affectedNodeIds,
            List<ImpactAnalysisResult.RiskPoint> riskPoints) {

        Set<String> allNodeIds = new HashSet<>(changedNodes);
        allNodeIds.addAll(affectedNodeIds);

        Map<String, Object> graphData = neo4jService.searchByNodeIds(new ArrayList<>(allNodeIds));

        Map<String, String> riskLevelMap = new HashMap<>();
        Map<String, Double> riskScoreMap = new HashMap<>();
        for (ImpactAnalysisResult.RiskPoint rp : riskPoints) {
            riskLevelMap.put(rp.getQualifiedName(), rp.getRiskLevel());
            riskScoreMap.put(rp.getQualifiedName(), rp.getRiskScore());
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) graphData.get("nodes");
        if (nodes != null) {
            for (Map<String, Object> node : nodes) {
                String qName = (String) node.get("qualifiedName");
                if (changedNodes.contains(qName)) {
                    node.put("changeStatus", "CHANGED");
                    node.put("riskLevel", "CHANGED");
                } else if (riskLevelMap.containsKey(qName)) {
                    node.put("changeStatus", "AFFECTED");
                    node.put("riskLevel", riskLevelMap.get(qName));
                    node.put("riskScore", riskScoreMap.get(qName));
                } else if (affectedNodeIds.contains(qName)) {
                    node.put("changeStatus", "AFFECTED");
                    node.put("riskLevel", "LOW");
                }
            }
        }

        return graphData;
    }
}
