package com.codesearch.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmbeddingModel {
    private String modelId;
    private String modelName;
    private String modelPath;
    private String modelType;
    private int dimension;
    private String description;
    private boolean isActive;
    private boolean isPrivate;
    private LocalDateTime createdAt;
    private LocalDateTime lastUsedAt;
    private long indexSize;
    private List<String> supportedLanguages;
}
