package com.codesearch.controller;

import com.codesearch.model.EmbeddingModel;
import com.codesearch.service.EmbeddingModelManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/models")
@RequiredArgsConstructor
public class EmbeddingModelController {

    private final EmbeddingModelManager modelManager;

    @GetMapping
    public ResponseEntity<List<EmbeddingModel>> listModels() {
        return ResponseEntity.ok(modelManager.listModels());
    }

    @GetMapping("/{modelId}")
    public ResponseEntity<EmbeddingModel> getModel(@PathVariable String modelId) {
        return modelManager.getModel(modelId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/active")
    public ResponseEntity<EmbeddingModel> getActiveModel() {
        return ResponseEntity.ok(modelManager.getActiveModel());
    }

    @PostMapping("/{modelId}/switch")
    public ResponseEntity<EmbeddingModel> switchModel(@PathVariable String modelId) {
        try {
            EmbeddingModel model = modelManager.switchModel(modelId);
            return ResponseEntity.ok(model);
        } catch (Exception e) {
            log.error("Failed to switch model", e);
            return ResponseEntity.badRequest().build();
        }
    }

    @PostMapping
    public ResponseEntity<EmbeddingModel> registerModel(@RequestBody Map<String, Object> request) {
        try {
            String modelId = (String) request.get("modelId");
            String modelName = (String) request.getOrDefault("modelName", modelId);
            String modelPath = (String) request.get("modelPath");
            int dimension = (int) request.getOrDefault("dimension", 768);
            String description = (String) request.getOrDefault("description", "");

            EmbeddingModel model = modelManager.registerCustomModel(
                    modelId, modelName, modelPath, dimension, description
            );
            return ResponseEntity.ok(model);
        } catch (Exception e) {
            log.error("Failed to register model", e);
            return ResponseEntity.badRequest().build();
        }
    }

    @DeleteMapping("/{modelId}")
    public ResponseEntity<Void> deleteModel(@PathVariable String modelId) {
        try {
            modelManager.deleteModel(modelId);
            return ResponseEntity.noContent().build();
        } catch (Exception e) {
            log.error("Failed to delete model", e);
            return ResponseEntity.badRequest().build();
        }
    }

    @PostMapping("/{modelId}/index/rebuild")
    public ResponseEntity<Map<String, String>> rebuildIndex(@PathVariable String modelId) {
        try {
            modelManager.triggerRebuildIndex(modelId);
            return ResponseEntity.ok(Map.of(
                    "status", "success",
                    "message", "Index rebuild triggered for model: " + modelId
            ));
        } catch (Exception e) {
            log.error("Failed to rebuild index", e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "status", "error",
                    "message", e.getMessage()
            ));
        }
    }

    @PostMapping("/{modelId}/index/hot-swap")
    public ResponseEntity<Map<String, Object>> hotSwapIndex(@PathVariable String modelId) {
        try {
            Map<String, Object> result = modelManager.rebuildIndexHotSwap(modelId);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Failed to hot swap index", e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "status", "error",
                    "message", e.getMessage()
            ));
        }
    }

    @GetMapping("/{modelId}/status")
    public ResponseEntity<Map<String, Object>> getModelStatus(@PathVariable String modelId) {
        try {
            Map<String, Object> status = modelManager.getModelStatus(modelId);
            return ResponseEntity.ok(status);
        } catch (Exception e) {
            log.error("Failed to get model status", e);
            return ResponseEntity.badRequest().build();
        }
    }
}
