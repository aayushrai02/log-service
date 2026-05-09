package com.search.logservice.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.DateFormat;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;

import java.time.Instant;

@Document(indexName = "logs")
public class LogEventDocument {

    @Id
    private String id;

    @Field(type = FieldType.Date, format = DateFormat.date_optional_time)
    private Instant timestamp;

    // Keyword = exact match (used for filtering by level/service)
    @Field(type = FieldType.Keyword)
    private String level;

    @Field(type = FieldType.Keyword)
    private String service;

    // Text = full-text search (used for keyword search in message)
    // english analyzer enables stemming: "fund" matches "funds", "funding", "funded"
    @Field(type = FieldType.Text, analyzer = "english")
    private String message;

    @Field(type = FieldType.Keyword)
    private String traceId;

    public LogEventDocument() {}

    public LogEventDocument(String id, Instant timestamp, String level, String service, String message, String traceId) {
        this.id = id;
        this.timestamp = timestamp;
        this.level = level;
        this.service = service;
        this.message = message;
        this.traceId = traceId;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }
    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }
    public String getService() { return service; }
    public void setService(String service) { this.service = service; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getTraceId() { return traceId; }
    public void setTraceId(String traceId) { this.traceId = traceId; }
}
