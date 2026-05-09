package com.search.logservice.model;

import java.time.Instant;
import java.util.List;

public class LogSearchResult {

    private final String id;
    private final Instant timestamp;
    private final String level;
    private final String service;
    private final String message;
    private final String traceId;
    private final List<String> messageHighlights;

    public LogSearchResult(LogEventDocument doc, List<String> messageHighlights) {
        this.id = doc.getId();
        this.timestamp = doc.getTimestamp();
        this.level = doc.getLevel();
        this.service = doc.getService();
        this.message = doc.getMessage();
        this.traceId = doc.getTraceId();
        this.messageHighlights = messageHighlights;
    }

    public String getId() { return id; }
    public Instant getTimestamp() { return timestamp; }
    public String getLevel() { return level; }
    public String getService() { return service; }
    public String getMessage() { return message; }
    public String getTraceId() { return traceId; }
    public List<String> getMessageHighlights() { return messageHighlights; }
}
