package com.codesearch.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CodeNode {
    private String id;
    private String name;
    private String qualifiedName;
    private String type;
    private String filePath;
    private Integer startLine;
    private Integer endLine;
    private String sourceCode;
    private String language;
    private String repository;
}
