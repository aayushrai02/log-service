package com.search.logservice.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.search.logservice.model.BulkIngestRequest;
import com.search.logservice.model.LogEvent;
import com.search.logservice.model.LogEventRequest;
import com.search.logservice.model.PagedResponse;
import com.search.logservice.service.LogEventService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(LogEventController.class)
class LogEventControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockBean  private LogEventService logEventService;

    @Test
    void ingest_validRequest_returns202() throws Exception {
        LogEventRequest request = new LogEventRequest("ERROR", "order-service", "Payment failed", "trace-1");

        mockMvc.perform(post("/logs/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isAccepted());

        verify(logEventService).publish(any(LogEventRequest.class));
    }

    @Test
    void ingest_missingRequiredField_returns400WithFieldError() throws Exception {
        // missing "service" field
        String body = """
                { "level": "ERROR", "message": "Something broke", "traceId": "trace-1" }
                """;

        mockMvc.perform(post("/logs/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.service").exists());

        verify(logEventService, never()).publish(any());
    }

    @Test
    void ingest_invalidLevel_returns400WithMessage() throws Exception {
        String body = """
                { "level": "CRITICAL", "service": "order-service", "message": "Down", "traceId": "t1" }
                """;

        mockMvc.perform(post("/logs/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.level").value("level must be one of: ERROR, WARN, INFO, DEBUG"));

        verify(logEventService, never()).publish(any());
    }

    @Test
    void findRecent_returns200WithLogList() throws Exception {
        LogEvent event = new LogEvent("INFO", "auth-service", "Login", "trace-2");
        when(logEventService.findRecent()).thenReturn(List.of(event));

        mockMvc.perform(get("/logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].level").value("INFO"))
                .andExpect(jsonPath("$[0].service").value("auth-service"));
    }

    @Test
    void search_returns200WithPagedEnvelope() throws Exception {
        PagedResponse<Object> response = new PagedResponse<>(Collections.emptyList(), 0, 20, 0L);
        // search(keyword, level, service, traceId, from, to, page, size, sort) — 9 args
        when(logEventService.search(isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), anyInt(), anyInt(), anyString()))
                .thenReturn((PagedResponse) response);

        mockMvc.perform(get("/logs/search"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void bulkIngest_validRequest_returns202WithAcceptedCount() throws Exception {
        BulkIngestRequest bulk = new BulkIngestRequest();
        bulk.setEvents(List.of(
                new LogEventRequest("ERROR", "order-service", "Payment failed", "trace-1"),
                new LogEventRequest("INFO",  "auth-service",  "User logged in", "trace-2")
        ));

        mockMvc.perform(post("/logs/ingest/bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bulk)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.accepted").value(2));

        verify(logEventService, times(2)).publish(any(LogEventRequest.class));
    }

    @Test
    void bulkIngest_emptyList_returns400() throws Exception {
        String body = """
                { "events": [] }
                """;

        mockMvc.perform(post("/logs/ingest/bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verify(logEventService, never()).publish(any());
    }

    @Test
    void bulkIngest_exceeds100Events_returns400() throws Exception {
        List<LogEventRequest> events = Collections.nCopies(
                101, new LogEventRequest("INFO", "svc", "msg", "trace-x"));
        BulkIngestRequest bulk = new BulkIngestRequest();
        bulk.setEvents(events);

        mockMvc.perform(post("/logs/ingest/bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bulk)))
                .andExpect(status().isBadRequest());

        verify(logEventService, never()).publish(any());
    }
}
