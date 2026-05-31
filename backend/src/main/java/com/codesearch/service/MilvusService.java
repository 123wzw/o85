package com.codesearch.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MilvusService {

    private final EmbeddingService embeddingService;

    public void insertEmbeddings(List<String> nodeIds, List<float[]> embeddings, List<String> sourceCodes) {
        log.info("Inserting {} embeddings to Milvus via Python service", nodeIds.size());
    }

    public List<String> searchSimilar(float[] queryEmbedding, int topK) {
        log.info("Searching for top {} similar vectors in Milvus via Python service", topK);
        return Collections.emptyList();
    }

    public List<VectorSearchResult> searchWithScores(String query, int topK) {
        List<Map<String, Object>> rawResults = embeddingService.searchSimilar(query, topK);
        List<VectorSearchResult> results = new ArrayList<>();

        for (Map<String, Object> raw : rawResults) {
            try {
                String id = (String) raw.get("id");
                double score = ((Number) raw.get("score")).doubleValue();
                String sourceCode = (String) raw.getOrDefault("source_code", "");

                results.add(VectorSearchResult.builder()
                        .nodeId(id)
                        .qualifiedName(id)
                        .score(score)
                        .sourceCode(sourceCode)
                        .build());
            } catch (Exception e) {
                log.warn("Failed to parse vector search result: {}", raw, e);
            }
        }

        log.info("Vector search returned {} results for query: {}", results.size(), query);
        return results;
    }

    public List<String> searchNodeIds(String query, int topK) {
        return searchWithScores(query, topK).stream()
                .map(VectorSearchResult::getQualifiedName)
                .collect(Collectors.toList());
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class VectorSearchResult {
        private String nodeId;
        private String qualifiedName;
        private double score;
        private String sourceCode;
    }
}
