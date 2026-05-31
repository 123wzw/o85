package com.codesearch.service;

import com.codesearch.model.EmbeddingModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.io.File;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmbeddingModelManager {

    private final RestTemplate restTemplate;

    @Value("${codesearch.vector.service.url:http://localhost:5000}")
    private String vectorServiceUrl;

    @Value("${codesearch.model.storage.path:./models}")
    private String modelStoragePath;

    private final Map<String, EmbeddingModel> modelRegistry = new ConcurrentHashMap<>();
    private String activeModelId;

    public void initialize() {
        loadDefaultModel();
        scanCustomModels();
    }

    private void loadDefaultModel() {
        EmbeddingModel defaultModel = EmbeddingModel.builder()
                .modelId("default")
                .modelName("all-MiniLM-L6-v2")
                .modelPath("sentence-transformers/all-MiniLM-L6-v2")
                .modelType("SENTENCE_TRANSFORMER")
                .dimension(384)
                .description("默认开源通用Embedding模型")
                .isActive(true)
                .isPrivate(false)
                .createdAt(LocalDateTime.now())
                .supportedLanguages(List.of("zh", "en"))
                .build();

        modelRegistry.put("default", defaultModel);
        activeModelId = "default";
    }

    private void scanCustomModels() {
        File storageDir = new File(modelStoragePath);
        if (!storageDir.exists()) {
            storageDir.mkdirs();
            return;
        }

        File[] modelDirs = storageDir.listFiles(File::isDirectory);
        if (modelDirs == null) return;

        for (File modelDir : modelDirs) {
            String modelId = modelDir.getName();
            if (!modelRegistry.containsKey(modelId)) {
                EmbeddingModel model = EmbeddingModel.builder()
                        .modelId(modelId)
                        .modelName(modelId)
                        .modelPath(modelDir.getAbsolutePath())
                        .modelType("CUSTOM")
                        .dimension(0)
                        .description("私有自定义模型")
                        .isActive(false)
                        .isPrivate(true)
                        .createdAt(LocalDateTime.now())
                        .supportedLanguages(List.of("zh", "en"))
                        .build();
                modelRegistry.put(modelId, model);
            }
        }
    }

    public List<EmbeddingModel> listModels() {
        return new ArrayList<>(modelRegistry.values());
    }

    public Optional<EmbeddingModel> getModel(String modelId) {
        return Optional.ofNullable(modelRegistry.get(modelId));
    }

    public EmbeddingModel getActiveModel() {
        return modelRegistry.get(activeModelId);
    }

    public EmbeddingModel switchModel(String modelId) {
        if (!modelRegistry.containsKey(modelId)) {
            throw new IllegalArgumentException("Model not found: " + modelId);
        }

        try {
            String switchUrl = vectorServiceUrl + "/model/switch";
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> body = Map.of("model_id", modelId);
            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    switchUrl,
                    HttpMethod.POST,
                    request,
                    new ParameterizedTypeReference<>() {}
            );

            if (response.getBody() != null && "success".equals(response.getBody().get("status"))) {
                for (EmbeddingModel model : modelRegistry.values()) {
                    model.setActive(false);
                }
                EmbeddingModel newActiveModel = modelRegistry.get(modelId);
                newActiveModel.setActive(true);
                newActiveModel.setLastUsedAt(LocalDateTime.now());
                activeModelId = modelId;

                log.info("Switched to model: {}", modelId);
                return newActiveModel;
            } else {
                throw new RuntimeException("Failed to switch model in Python service");
            }
        } catch (Exception e) {
            log.error("Failed to switch model: {}", modelId, e);
            throw new RuntimeException("Failed to switch model: " + e.getMessage(), e);
        }
    }

    public EmbeddingModel registerCustomModel(String modelId, String modelName, String modelPath,
                                               int dimension, String description) {
        if (modelRegistry.containsKey(modelId)) {
            throw new IllegalArgumentException("Model ID already exists: " + modelId);
        }

        EmbeddingModel model = EmbeddingModel.builder()
                .modelId(modelId)
                .modelName(modelName)
                .modelPath(modelPath)
                .modelType("CUSTOM")
                .dimension(dimension)
                .description(description)
                .isActive(false)
                .isPrivate(true)
                .createdAt(LocalDateTime.now())
                .supportedLanguages(List.of("zh", "en"))
                .build();

        try {
            String loadUrl = vectorServiceUrl + "/model/load";
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> body = Map.of(
                    "model_id", modelId,
                    "model_path", modelPath,
                    "dimension", dimension
            );
            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    loadUrl,
                    HttpMethod.POST,
                    request,
                    new ParameterizedTypeReference<>() {}
            );

            if (response.getBody() != null && "success".equals(response.getBody().get("status"))) {
                modelRegistry.put(modelId, model);
                log.info("Registered custom model: {}", modelId);
                return model;
            } else {
                throw new RuntimeException("Failed to load model in Python service");
            }
        } catch (Exception e) {
            log.error("Failed to register model: {}", modelId, e);
            throw new RuntimeException("Failed to register model: " + e.getMessage(), e);
        }
    }

    public void triggerRebuildIndex(String modelId) {
        if (!modelRegistry.containsKey(modelId)) {
            throw new IllegalArgumentException("Model not found: " + modelId);
        }

        try {
            String rebuildUrl = vectorServiceUrl + "/index/rebuild";
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> body = Map.of("model_id", modelId);
            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    rebuildUrl,
                    HttpMethod.POST,
                    request,
                    new ParameterizedTypeReference<>() {}
            );

            if (response.getBody() == null || !"success".equals(response.getBody().get("status"))) {
                throw new RuntimeException("Failed to rebuild index");
            }

            log.info("Index rebuild triggered for model: {}", modelId);
        } catch (Exception e) {
            log.error("Failed to rebuild index: {}", modelId, e);
            throw new RuntimeException("Failed to rebuild index: " + e.getMessage(), e);
        }
    }

    public void deleteModel(String modelId) {
        if ("default".equals(modelId)) {
            throw new IllegalArgumentException("Cannot delete default model");
        }
        if (modelId.equals(activeModelId)) {
            throw new IllegalArgumentException("Cannot delete active model, please switch first");
        }

        EmbeddingModel model = modelRegistry.remove(modelId);
        if (model == null) {
            throw new IllegalArgumentException("Model not found: " + modelId);
        }

        try {
            String deleteUrl = vectorServiceUrl + "/model/delete";
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> body = Map.of("model_id", modelId);
            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

            restTemplate.exchange(
                    deleteUrl,
                    HttpMethod.POST,
                    request,
                    new ParameterizedTypeReference<>() {}
            );
        } catch (Exception e) {
            log.warn("Failed to delete model from Python service: {}", modelId, e);
        }

        log.info("Deleted model: {}", modelId);
    }

    public Map<String, Object> getModelStatus(String modelId) {
        if (!modelRegistry.containsKey(modelId)) {
            throw new IllegalArgumentException("Model not found: " + modelId);
        }

        try {
            String statusUrl = vectorServiceUrl + "/model/status?model_id=" + modelId;
            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    statusUrl,
                    HttpMethod.GET,
                    null,
                    new ParameterizedTypeReference<>() {}
            );

            if (response.getBody() != null) {
                return response.getBody();
            }
        } catch (Exception e) {
            log.error("Failed to get model status: {}", modelId, e);
        }

        return Map.of(
                "model_id", modelId,
                "status", "unknown",
                "loaded", false
        );
    }

    public Map<String, Object> rebuildIndexHotSwap(String modelId) {
        if (!modelRegistry.containsKey(modelId)) {
            throw new IllegalArgumentException("Model not found: " + modelId);
        }

        try {
            String hotSwapUrl = vectorServiceUrl + "/index/hot-swap";
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> body = Map.of("model_id", modelId);
            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    hotSwapUrl,
                    HttpMethod.POST,
                    request,
                    new ParameterizedTypeReference<>() {}
            );

            if (response.getBody() != null) {
                return response.getBody();
            }

            throw new RuntimeException("Hot swap failed");
        } catch (Exception e) {
            log.error("Failed to hot swap index: {}", modelId, e);
            throw new RuntimeException("Failed to hot swap index: " + e.getMessage(), e);
        }
    }
}
