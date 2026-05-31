package com.codesearch.service;

import com.codesearch.model.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SearchService {

    private final Neo4jService neo4jService;
    private final MilvusService milvusService;
    private final RerankService rerankService;

    public SearchResult search(String query) {
        log.info("Processing hybrid search query: {}", query);

        Map<String, Object> keywordResults = neo4jService.searchByKeyword(query);
        List<CodeNodeMatch> keywordMatches = extractMatchesFromGraph(keywordResults, "keyword");

        List<MilvusService.VectorSearchResult> vectorResults = milvusService.searchWithScores(query, 30);
        List<CodeNodeMatch> semanticMatches = buildSemanticMatches(vectorResults);

        Map<String, Object> semanticGraph = Collections.emptyMap();
        if (!vectorResults.isEmpty()) {
            List<String> nodeIds = vectorResults.stream()
                    .map(MilvusService.VectorSearchResult::getQualifiedName)
                    .collect(Collectors.toList());
            semanticGraph = neo4jService.searchByNodeIds(nodeIds);
        }

        List<CodeNodeMatch> combinedCandidates = combineMatches(keywordMatches, semanticMatches);

        List<CodeNodeMatch> rerankedMatches = rerankService.rerank(combinedCandidates, query);

        rerankedMatches = rerankedMatches.stream()
                .filter(m -> m.getScore() > 0.15)
                .limit(30)
                .collect(Collectors.toList());

        Map<String, Object> mergedGraph = mergeGraphs(keywordResults, semanticGraph);
        updateGraphWithScores(mergedGraph, rerankedMatches);

        List<CallPath> callPaths = extractCallPaths(rerankedMatches, query);

        return SearchResult.builder()
                .query(query)
                .nodeMatches(rerankedMatches)
                .callPaths(callPaths)
                .graphData(mergedGraph)
                .build();
    }

    @SuppressWarnings("unchecked")
    private List<CodeNodeMatch> extractMatchesFromGraph(Map<String, Object> graphData, String source) {
        List<CodeNodeMatch> matches = new ArrayList<>();
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) graphData.getOrDefault("nodes", List.of());
        Map<String, Double> scores = (Map<String, Double>) graphData.getOrDefault("scores", Collections.emptyMap());

        for (Map<String, Object> nodeMap : nodes) {
            String qName = (String) nodeMap.get("qualifiedName");
            String nodeType = (String) nodeMap.get("type");

            if (isNoiseNode(nodeType, qName)) {
                continue;
            }

            double score = scores.getOrDefault(qName, 0.5);
            if (nodeMap.containsKey("keywordScore")) {
                score = ((Number) nodeMap.get("keywordScore")).doubleValue();
            }

            CodeNode node = buildCodeNode(nodeMap);
            matches.add(CodeNodeMatch.builder()
                    .node(node)
                    .score(score)
                    .matchReason(source + "_match")
                    .build());
        }

        return matches;
    }

    private List<CodeNodeMatch> buildSemanticMatches(List<MilvusService.VectorSearchResult> vectorResults) {
        List<CodeNodeMatch> matches = new ArrayList<>();

        for (MilvusService.VectorSearchResult result : vectorResults) {
            if (isNoiseNode(null, result.getQualifiedName())) {
                continue;
            }

            CodeNode node = CodeNode.builder()
                    .id(result.getNodeId())
                    .qualifiedName(result.getQualifiedName())
                    .sourceCode(result.getSourceCode())
                    .name(extractSimpleName(result.getQualifiedName()))
                    .build();

            matches.add(CodeNodeMatch.builder()
                    .node(node)
                    .score(result.getScore())
                    .matchReason("semantic_match")
                    .build());
        }

        return matches;
    }

    private List<CodeNodeMatch> combineMatches(List<CodeNodeMatch> keywordMatches,
                                                List<CodeNodeMatch> semanticMatches) {
        Map<String, CodeNodeMatch> combined = new LinkedHashMap<>();

        for (CodeNodeMatch match : keywordMatches) {
            String key = getMatchKey(match);
            combined.merge(key, match, (existing, newMatch) -> {
                double maxScore = Math.max(existing.getScore(), newMatch.getScore());
                String reasons = existing.getMatchReason() + "、" + newMatch.getMatchReason();
                return CodeNodeMatch.builder()
                        .node(existing.getNode())
                        .score(maxScore)
                        .matchReason(reasons)
                        .build();
            });
        }

        for (CodeNodeMatch match : semanticMatches) {
            String key = getMatchKey(match);
            combined.merge(key, match, (existing, newMatch) -> {
                double blendedScore = existing.getScore() * 0.6 + newMatch.getScore() * 0.4;
                String reasons = existing.getMatchReason() + "、" + newMatch.getMatchReason();
                return CodeNodeMatch.builder()
                        .node(existing.getNode())
                        .score(blendedScore)
                        .matchReason(reasons)
                        .build();
            });
        }

        return new ArrayList<>(combined.values());
    }

    private String getMatchKey(CodeNodeMatch match) {
        String key = match.getNode().getQualifiedName();
        return key != null ? key : match.getNode().getName();
    }

    private String extractSimpleName(String qualifiedName) {
        if (qualifiedName == null) return "";
        int lastDot = qualifiedName.lastIndexOf('.');
        return lastDot >= 0 ? qualifiedName.substring(lastDot + 1) : qualifiedName;
    }

    private boolean isNoiseNode(String nodeType, String qualifiedName) {
        if (qualifiedName == null) return true;

        String lower = qualifiedName.toLowerCase();
        if (lower.contains("java.lang") || lower.contains("java.util")) {
            if (!lower.contains("payment") && !lower.contains("service") && !lower.contains("controller")) {
                return true;
            }
        }

        if (lower.contains("$lambda$")) return true;
        if (lower.startsWith("java.") && !lower.contains("com.")) return true;

        return false;
    }

    private CodeNode buildCodeNode(Map<String, Object> nodeMap) {
        return CodeNode.builder()
                .id((String) nodeMap.get("id"))
                .name((String) nodeMap.get("name"))
                .qualifiedName((String) nodeMap.get("qualifiedName"))
                .type((String) nodeMap.get("type"))
                .filePath((String) nodeMap.get("filePath"))
                .startLine(nodeMap.get("startLine") != null ? ((Number) nodeMap.get("startLine")).intValue() : null)
                .endLine(nodeMap.get("endLine") != null ? ((Number) nodeMap.get("endLine")).intValue() : null)
                .sourceCode((String) nodeMap.get("sourceCode"))
                .language((String) nodeMap.get("language"))
                .repository((String) nodeMap.get("repository"))
                .build();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> mergeGraphs(Map<String, Object> graph1, Map<String, Object> graph2) {
        Map<String, Map<String, Object>> mergedNodes = new LinkedHashMap<>();
        Map<String, Map<String, Object>> mergedEdges = new LinkedHashMap<>();

        for (Map<String, Object> node : (List<Map<String, Object>>) graph1.getOrDefault("nodes", List.of())) {
            String key = (String) node.get("qualifiedName");
            if (key == null) key = (String) node.get("id");
            mergedNodes.merge(key, node, (existing, newNode) -> {
                existing.putAll(newNode);
                return existing;
            });
        }

        for (Map<String, Object> node : (List<Map<String, Object>>) graph2.getOrDefault("nodes", List.of())) {
            String key = (String) node.get("qualifiedName");
            if (key == null) key = (String) node.get("id");
            mergedNodes.merge(key, node, (existing, newNode) -> {
                existing.putAll(newNode);
                return existing;
            });
        }

        for (Map<String, Object> edge : (List<Map<String, Object>>) graph1.getOrDefault("edges", List.of())) {
            String key = (String) edge.get("id");
            mergedEdges.put(key, edge);
        }

        for (Map<String, Object> edge : (List<Map<String, Object>>) graph2.getOrDefault("edges", List.of())) {
            String key = (String) edge.get("id");
            mergedEdges.put(key, edge);
        }

        return Map.of(
                "nodes", new ArrayList<>(mergedNodes.values()),
                "edges", new ArrayList<>(mergedEdges.values())
        );
    }

    @SuppressWarnings("unchecked")
    private void updateGraphWithScores(Map<String, Object> graphData, List<CodeNodeMatch> matches) {
        Map<String, Double> scoreMap = new HashMap<>();
        for (CodeNodeMatch match : matches) {
            String key = match.getNode().getQualifiedName();
            if (key != null) {
                scoreMap.put(key, match.getScore());
            }
        }

        List<Map<String, Object>> nodes = (List<Map<String, Object>>) graphData.get("nodes");
        if (nodes != null) {
            for (Map<String, Object> node : nodes) {
                String qName = (String) node.get("qualifiedName");
                if (scoreMap.containsKey(qName)) {
                    node.put("finalScore", scoreMap.get(qName));
                }
            }
        }
    }

    private List<CallPath> extractCallPaths(List<CodeNodeMatch> matches, String query) {
        List<CallPath> paths = new ArrayList<>();

        if (matches.size() < 2) return paths;

        List<CodeNodeMatch> topMatches = matches.stream()
                .filter(m -> m.getNode().getQualifiedName() != null)
                .limit(5)
                .collect(Collectors.toList());

        for (int i = 0; i < topMatches.size(); i++) {
            for (int j = i + 1; j < topMatches.size(); j++) {
                try {
                    CodeNode nodeA = topMatches.get(i).getNode();
                    CodeNode nodeB = topMatches.get(j).getNode();

                    Map<String, Object> pathResult = neo4jService.getShortestPath(
                            nodeA.getQualifiedName(), nodeB.getQualifiedName()
                    );

                    @SuppressWarnings("unchecked")
                    List<Map<String, Object>> pathNodes = (List<Map<String, Object>>) pathResult.get("nodes");

                    if (pathNodes != null && !pathNodes.isEmpty() && pathNodes.size() <= 6) {
                        List<CodeNode> codeNodes = new ArrayList<>();
                        for (Map<String, Object> n : pathNodes) {
                            codeNodes.add(buildCodeNode(n));
                        }

                        paths.add(CallPath.builder()
                                .nodes(codeNodes)
                                .relations(Collections.emptyList())
                                .description(String.format("%s → %s 的调用链", nodeA.getName(), nodeB.getName()))
                                .build());
                    }
                } catch (Exception e) {
                    log.debug("Failed to find path between nodes", e);
                }
            }
        }

        return paths.stream().limit(3).collect(Collectors.toList());
    }
}
