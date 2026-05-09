package com.search.logservice.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public class BulkIngestRequest {

    @NotNull(message = "events list is required")
    @Size(min = 1, max = 100, message = "Bulk request must contain between 1 and 100 events")
    @Valid
    private List<LogEventRequest> events;

    public BulkIngestRequest() {}

    public List<LogEventRequest> getEvents() { return events; }
    public void setEvents(List<LogEventRequest> events) { this.events = events; }
}
