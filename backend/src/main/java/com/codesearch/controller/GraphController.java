package com.codesearch.controller;

import com.codesearch.service.Neo4jService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/graph")
@RequiredArgsConstructor
public class GraphController {

    private final Neo4jService neo4jService;

    @GetMapping
    public ResponseEntity<Map<String, Object>> getGraph(
            @RequestParam(required = false) String repository) {
        return ResponseEntity.ok(neo4jService.getFullGraph(repository));
    }

    @GetMapping("/search")
    public ResponseEntity<Map<String, Object>> searchGraph(@RequestParam String keyword) {
        return ResponseEntity.ok(neo4jService.searchByKeyword(keyword));
    }
}
