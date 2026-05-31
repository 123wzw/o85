package com.codesearch.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmbeddingService {

    private final RestTemplate restTemplate;

    @Value("${codesearch.embedding.api-url}")
    private String embeddingApiUrl;

    @Value("${codesearch.vector.service.url:http://localhost:5000}")
    private String vectorServiceUrl;

    public List<float[]> getEmbeddings(List<String> texts) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> body = Map.of("texts", texts);

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    embeddingApiUrl,
                    HttpMethod.POST,
                    request,
                    new ParameterizedTypeReference<>() {}
            );

            if (response.getBody() != null && response.getBody().containsKey("embeddings")) {
                @SuppressWarnings("unchecked")
                List<List<Double>> rawEmbeddings = (List<List<Double>>) response.getBody().get("embeddings");
                List<float[]> embeddings = new ArrayList<>();
                for (List<Double> raw : rawEmbeddings) {
                    float[] arr = new float[raw.size()];
                    for (int i = 0; i < raw.size(); i++) {
                        arr[i] = raw.get(i).floatValue();
                    }
                    embeddings.add(arr);
                }
                return embeddings;
            }
        } catch (Exception e) {
            log.error("Failed to get embeddings from Python service", e);
        }
        return Collections.emptyList();
    }

    public float[] getSingleEmbedding(String text) {
        List<float[]> result = getEmbeddings(List.of(text));
        return result.isEmpty() ? new float[0] : result.get(0);
    }

    public void triggerIndexing(String repository) {
        try {
            String indexUrl = vectorServiceUrl + "/index-repo";
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> body = Map.of("repository", repository);
            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    indexUrl,
                    HttpMethod.POST,
                    request,
                    new ParameterizedTypeReference<>() {}
            );

            log.info("Vector indexing triggered for {}: {}", repository, response.getBody());
        } catch (Exception e) {
            log.error("Failed to trigger vector indexing", e);
            throw e;
        }
    }

    public List<Map<String, Object>> searchSimilar(String query, int topK) {
        try {
            String searchUrl = vectorServiceUrl + "/search";
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> body = Map.of("query", query, "top_k", topK);
            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    searchUrl,
                    HttpMethod.POST,
                    request,
                    new ParameterizedTypeReference<>() {}
            );

            if (response.getBody() != null && response.getBody().containsKey("results")) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> results = (List<Map<String, Object>>) response.getBody().get("results");
                return results;
            }
        } catch (Exception e) {
            log.error("Failed to search similar vectors", e);
        }
        return Collections.emptyList();
    }
}
