package com.codesearch.controller;

import com.codesearch.model.RepoScanRequest;
import com.codesearch.service.GitScannerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/repo")
@RequiredArgsConstructor
public class RepoController {

    private final GitScannerService gitScannerService;

    @PostMapping("/scan")
    public ResponseEntity<Map<String, String>> scanRepository(@RequestBody RepoScanRequest request) {
        log.info("Received scan request for: {}", request.getRepoUrl());
        try {
            gitScannerService.scanRepository(request.getRepoUrl(), request.getBranch());
            return ResponseEntity.ok(Map.of(
                    "status", "success",
                    "message", "Repository scanned successfully"
            ));
        } catch (Exception e) {
            log.error("Failed to scan repository", e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "status", "error",
                    "message", e.getMessage()
            ));
        }
    }
}
