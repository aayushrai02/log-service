package com.search.logservice.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class LogEventRequest {

    @NotBlank(message = "level is required")
    @Pattern(regexp = "ERROR|WARN|INFO|DEBUG", message = "level must be one of: ERROR, WARN, INFO, DEBUG")
    private String level;

    @NotBlank(message = "service is required")
    private String service;

    @NotBlank(message = "message is required")
    private String message;

    private String traceId;

    public LogEventRequest() {}

    public LogEventRequest(String level, String service, String message, String traceId) {
        this.level = level;
        this.service = service;
        this.message = message;
        this.traceId = traceId;
    }

    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }
    public String getService() { return service; }
    public void setService(String service) { this.service = service; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getTraceId() { return traceId; }
    public void setTraceId(String traceId) { this.traceId = traceId; }
}
