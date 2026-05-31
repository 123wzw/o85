package com.codesearch.controller;

import com.codesearch.model.SearchResult;
import com.codesearch.service.SearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
public class SearchController {

    private final SearchService searchService;

    @GetMapping
    public ResponseEntity<SearchResult> search(@RequestParam String q) {
        log.info("Search query: {}", q);
        try {
            SearchResult result = searchService.search(q);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("Search failed", e);
            return ResponseEntity.internalServerError().build();
        }
    }
}
