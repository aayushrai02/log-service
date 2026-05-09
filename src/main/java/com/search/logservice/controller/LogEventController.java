package com.search.logservice.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.search.logservice.model.BulkIngestRequest;
import com.search.logservice.model.LogEvent;
import com.search.logservice.model.LogEventRequest;
import com.search.logservice.model.LogSearchResult;
import com.search.logservice.model.PagedResponse;
import com.search.logservice.service.LogEventService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/logs")
@CrossOrigin(origins = "${app.cors.allowed-origins}")
public class LogEventController {

    private final LogEventService logEventService;

    public LogEventController(LogEventService logEventService) {
        this.logEventService = logEventService;
    }

    // Accepts a log event and publishes it to Kafka
    // The Kafka consumer handles saving to H2 + indexing to Elasticsearch
    @PostMapping("/ingest")
    public ResponseEntity<String> ingest(@Valid @RequestBody LogEventRequest request) {
        logEventService.publish(request);
        return ResponseEntity.accepted().body("Log event accepted");
    }

    // Accepts up to 100 log events and publishes each to Kafka
    @PostMapping("/ingest/bulk")
    public ResponseEntity<Map<String, Integer>> bulkIngest(@Valid @RequestBody BulkIngestRequest request) {
        request.getEvents().forEach(logEventService::publish);
        return ResponseEntity.accepted().body(Map.of("accepted", request.getEvents().size()));
    }

    // Returns last 100 log events from H2 (source of truth), newest first
    @GetMapping
    public ResponseEntity<List<LogEvent>> findRecent() {
        return ResponseEntity.ok(logEventService.findRecent());
    }

    // Full-text + filter search against Elasticsearch
    // All query params are optional; page/size/sort control pagination and ordering
    // Example: GET /logs/search?keyword=payment+failed&level=ERROR&service=order-service&page=0&size=20&sort=desc
    @GetMapping("/search")
    public ResponseEntity<PagedResponse<LogSearchResult>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String service,
            @RequestParam(required = false) String traceId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "desc") String sort) {

        int clampedSize = Math.min(size, 100);
        return ResponseEntity.ok(logEventService.search(keyword, level, service, traceId, from, to, page, clampedSize, sort));
    }
}
