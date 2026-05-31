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
public class ImpactAnalysisRequest {
    private String repoUrl;
    private String baseBranch;
    private String prBranch;
    private List<String> changedFiles;
    private String prTitle;
    private String prDescription;
}
