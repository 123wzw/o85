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
public class RerankService {

    private final Neo4jService neo4jService;

    private static final double KEYWORD_WEIGHT = 0.35;
    private static final double SEMANTIC_WEIGHT = 0.25;
    private static final double IMPORTANCE_WEIGHT = 0.20;
    private static final double TYPE_WEIGHT = 0.10;
    private static final double PROXIMITY_WEIGHT = 0.10;

    private static final Map<String, Double> TYPE_SCORES = Map.of(
            "CLASS", 1.0,
            "SEALED_CLASS", 0.95,
            "INTERFACE", 0.9,
            "RECORD", 0.85,
            "ENUM", 0.85,
            "CONSTRUCTOR", 0.8,
            "METHOD", 0.75,
            "UNKNOWN", 0.5
    );

    public List<CodeNodeMatch> rerank(List<CodeNodeMatch> candidates, String query) {
        if (candidates == null || candidates.isEmpty()) {
            return Collections.emptyList();
        }

        Map<String, Double> importanceScores = getImportanceScores();

        Set<String> candidateQualifiedNames = candidates.stream()
                .map(match -> match.getNode().getQualifiedName())
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<String, List<Map<String, Object>>> neighborsCache = new HashMap<>();
        for (String qName : candidateQualifiedNames) {
            try {
                List<Map<String, Object>> neighbors = neo4jService.getNeighbors(qName, 2);
                neighborsCache.put(qName, neighbors);
            } catch (Exception e) {
                neighborsCache.put(qName, Collections.emptyList());
            }
        }

        Set<String> queryKeywords = extractKeywords(query);

        List<RankedCandidate> rankedCandidates = new ArrayList<>();

        for (CodeNodeMatch candidate : candidates) {
            CodeNode node = candidate.getNode();
            String qName = node.getQualifiedName();

            double keywordScore = candidate.getScore();
            Double semanticScore = getSemanticScore(candidate);
            double importanceScore = importanceScores.getOrDefault(qName, 0.5);
            double typeScore = TYPE_SCORES.getOrDefault(node.getType(), 0.5);
            double proximityScore = calculateProximityScore(queryKeywords, node, neighborsCache.get(qName));

            double finalScore =
                    KEYWORD_WEIGHT * keywordScore +
                            SEMANTIC_WEIGHT * semanticScore +
                            IMPORTANCE_WEIGHT * importanceScore +
                            TYPE_WEIGHT * typeScore +
                            PROXIMITY_WEIGHT * proximityScore;

            finalScore = applyQuerySpecificBoosts(finalScore, query, node);

            String matchReason = buildMatchReason(
                    keywordScore, semanticScore, importanceScore, typeScore, proximityScore
            );

            rankedCandidates.add(new RankedCandidate(candidate, finalScore, matchReason));
        }

        rankedCandidates.sort((a, b) -> Double.compare(b.score, a.score));

        List<CodeNodeMatch> rerankedResults = new ArrayList<>();
        for (int i = 0; i < rankedCandidates.size(); i++) {
            RankedCandidate rc = rankedCandidates.get(i);
            CodeNodeMatch original = rc.match();
            CodeNodeMatch reranked = CodeNodeMatch.builder()
                    .node(original.getNode())
                    .score(rc.score())
                    .matchReason(rc.reason())
                    .build();
            rerankedResults.add(reranked);
        }

        rerankedResults = removeDuplicates(rerankedResults);
        rerankedResults = applyDiversityReranking(rerankedResults);

        log.info("Reranked {} candidates for query '{}'", rerankedResults.size(), query);
        return rerankedResults;
    }

    private Map<String, Double> getImportanceScores() {
        try {
            Map<String, Object> result = neo4jService.getPageRankScores();
            @SuppressWarnings("unchecked")
            Map<String, Double> scores = (Map<String, Double>) result.get("scores");
            if (scores != null) {
                return scores;
            }
        } catch (Exception e) {
            log.warn("Failed to get PageRank scores, using fallback");
        }

        Map<String, Object> result = neo4jService.computeFallbackImportanceScores();
        @SuppressWarnings("unchecked")
        Map<String, Double> scores = (Map<String, Double>) result.get("scores");
        return scores != null ? scores : Collections.emptyMap();
    }

    private double getSemanticScore(CodeNodeMatch match) {
        if (match.getNode() != null && match.getNode().getSourceCode() != null) {
            return Math.min(1.0, match.getScore() * 0.8 + 0.2);
        }
        return match.getScore();
    }

    private Set<String> extractKeywords(String query) {
        String[] words = query.toLowerCase().split("[^a-zA-Z0-9]+");
        Set<String> keywords = new HashSet<>();
        for (String word : words) {
            if (word.length() >= 2) {
                keywords.add(word);
            }
        }
        return keywords;
    }

    private double calculateProximityScore(Set<String> queryKeywords, CodeNode node,
                                           List<Map<String, Object>> neighbors) {
        if (queryKeywords.isEmpty() || neighbors == null || neighbors.isEmpty()) {
            return 0.5;
        }

        int neighborMatches = 0;
        int totalChecked = 0;

        for (Map<String, Object> neighbor : neighbors) {
            String name = (String) neighbor.get("name");
            String type = (String) neighbor.get("type");
            if (name == null) continue;

            totalChecked++;
            String lowerName = name.toLowerCase();
            for (String keyword : queryKeywords) {
                if (lowerName.contains(keyword)) {
                    neighborMatches++;
                    break;
                }
            }
        }

        return totalChecked > 0 ? (double) neighborMatches / totalChecked : 0.5;
    }

    private double applyQuerySpecificBoosts(double score, String query, CodeNode node) {
        String lowerQuery = query.toLowerCase();
        String nodeName = node.getName() != null ? node.getName().toLowerCase() : "";
        String sourceCode = node.getSourceCode() != null ? node.getSourceCode().toLowerCase() : "";

        if (lowerQuery.contains("支付") || lowerQuery.contains("payment")) {
            if (nodeName.contains("pay") || nodeName.contains("支付")
                    || sourceCode.contains("alipay") || sourceCode.contains("wechatpay")
                    || sourceCode.contains("payment") || sourceCode.contains("支付")) {
                score *= 1.3;
            }
        }

        if (lowerQuery.contains("认证") || lowerQuery.contains("登录") || lowerQuery.contains("auth")) {
            if (nodeName.contains("auth") || nodeName.contains("login") || nodeName.contains("认证")
                    || nodeName.contains("登录") || sourceCode.contains("jwt") || sourceCode.contains("token")) {
                score *= 1.25;
            }
        }

        if (lowerQuery.contains("数据库") || lowerQuery.contains("database") || lowerQuery.contains("sql")) {
            if (nodeName.contains("repository") || nodeName.contains("dao") || nodeName.contains("mapper")
                    || sourceCode.contains("@query") || sourceCode.contains("select") || sourceCode.contains("sql")) {
                score *= 1.2;
            }
        }

        if (lowerQuery.contains("接口") || lowerQuery.contains("api")) {
            if (nodeName.contains("controller") || nodeName.contains("api") || nodeName.contains("接口")
                    || sourceCode.contains("@requestmapping") || sourceCode.contains("@getmapping")
                    || sourceCode.contains("@postmapping")) {
                score *= 1.15;
            }
        }

        return Math.min(score, 1.0);
    }

    private String buildMatchReason(double keyword, double semantic, double importance,
                                    double type, double proximity) {
        List<String> reasons = new ArrayList<>();
        if (keyword >= 0.7) reasons.add("关键词强匹配");
        else if (keyword >= 0.4) reasons.add("关键词匹配");

        if (semantic >= 0.7) reasons.add("语义高度相关");
        else if (semantic >= 0.4) reasons.add("语义相关");

        if (importance >= 0.7) reasons.add("核心节点");

        if (type >= 0.8) reasons.add("关键类型");

        if (proximity >= 0.6) reasons.add("关联节点匹配");

        return reasons.isEmpty() ? "综合匹配" : String.join("、", reasons);
    }

    private List<CodeNodeMatch> removeDuplicates(List<CodeNodeMatch> matches) {
        Map<String, CodeNodeMatch> seen = new LinkedHashMap<>();
        for (CodeNodeMatch match : matches) {
            String key = match.getNode().getQualifiedName();
            if (key == null) {
                key = match.getNode().getName();
            }
            if (!seen.containsKey(key) || match.getScore() > seen.get(key).getScore()) {
                seen.put(key, match);
            }
        }
        return new ArrayList<>(seen.values());
    }

    private List<CodeNodeMatch> applyDiversityReranking(List<CodeNodeMatch> matches) {
        if (matches.size() <= 10) {
            return matches;
        }

        List<CodeNodeMatch> result = new ArrayList<>();
        Set<String> usedTypes = new HashSet<>();
        List<CodeNodeMatch> remaining = new ArrayList<>(matches);

        for (int i = 0; i < Math.min(matches.size(), 20); i++) {
            boolean foundDiverse = false;
            for (Iterator<CodeNodeMatch> it = remaining.iterator(); it.hasNext(); ) {
                CodeNodeMatch match = it.next();
                String type = match.getNode().getType();
                if (!usedTypes.contains(type)) {
                    result.add(match);
                    usedTypes.add(type);
                    it.remove();
                    foundDiverse = true;
                    break;
                }
            }
            if (!foundDiverse && !remaining.isEmpty()) {
                result.add(remaining.remove(0));
            }
        }

        return result;
    }

    public record RankedCandidate(CodeNodeMatch match, double score, String reason) {}
}
