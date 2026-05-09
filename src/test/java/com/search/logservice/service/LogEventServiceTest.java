package com.search.logservice.service;

import com.search.logservice.kafka.LogEventProducer;
import com.search.logservice.model.LogEvent;
import com.search.logservice.model.LogEventDocument;
import com.search.logservice.model.LogEventRequest;
import com.search.logservice.repository.LogEventRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LogEventServiceTest {

    @Mock private LogEventRepository logEventRepository;
    @Mock private ElasticsearchIndexer elasticsearchIndexer;
    @Mock private LogEventProducer logEventProducer;
    @Mock private ElasticsearchOperations elasticsearchOperations;
    @Mock private MeterRegistry meterRegistry;
    @Mock private Counter counter;

    private LogEventService logEventService;

    @BeforeEach
    void setUp() {
        when(meterRegistry.counter(anyString())).thenReturn(counter);
        logEventService = new LogEventService(
                logEventRepository, elasticsearchIndexer, logEventProducer,
                elasticsearchOperations, meterRegistry);
    }

    @Test
    void publish_delegatesToProducerAndIncrementsCounter() {
        LogEventRequest request = new LogEventRequest("ERROR", "order-service", "Payment failed", "trace-1");

        logEventService.publish(request);

        verify(logEventProducer).publish(request);
        verify(counter).increment();
    }

    @Test
    void save_persistsToH2BeforeIndexingToElasticsearch() {
        LogEventRequest request = new LogEventRequest("INFO", "auth-service", "User logged in", "trace-2");
        when(logEventRepository.save(any(LogEvent.class))).thenReturn(
                new LogEvent("INFO", "auth-service", "User logged in", "trace-2"));

        logEventService.save(request);

        // InOrder verifies H2 is committed BEFORE ES indexing — this is the dual-storage guarantee
        InOrder inOrder = inOrder(logEventRepository, elasticsearchIndexer);
        inOrder.verify(logEventRepository).save(any(LogEvent.class));
        inOrder.verify(elasticsearchIndexer).index(any(LogEventDocument.class));
    }

    @Test
    void save_propagatesCorrectFieldsToElasticsearchDocument() {
        LogEventRequest request = new LogEventRequest("WARN", "payment-service", "Retry attempt", "trace-3");
        LogEvent saved = new LogEvent("WARN", "payment-service", "Retry attempt", "trace-3");
        when(logEventRepository.save(any(LogEvent.class))).thenReturn(saved);

        logEventService.save(request);

        verify(elasticsearchIndexer).index(argThat(doc ->
                "WARN".equals(doc.getLevel()) &&
                "payment-service".equals(doc.getService()) &&
                "Retry attempt".equals(doc.getMessage()) &&
                "trace-3".equals(doc.getTraceId())
        ));
    }
}
