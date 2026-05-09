package com.search.logservice.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.search.logservice.model.LogEventRequest;
import com.search.logservice.service.LogEventService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LogEventConsumerTest {

    @Mock private LogEventService logEventService;
    @Mock private KafkaTemplate<String, String> kafkaTemplate;
    @Mock private MeterRegistry meterRegistry;
    @Mock private Counter counter;

    private LogEventConsumer consumer;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @BeforeEach
    void setUp() {
        when(meterRegistry.counter(anyString())).thenReturn(counter);
        consumer = new LogEventConsumer(logEventService, objectMapper, kafkaTemplate, meterRegistry);
        // @Value fields aren't injected when constructing manually — set via reflection
        ReflectionTestUtils.setField(consumer, "dlqTopic", "log-events-dlq");
        MDC.clear();
    }

    @Test
    void consume_validMessage_callsSave() throws Exception {
        String json = objectMapper.writeValueAsString(
                new LogEventRequest("ERROR", "order-service", "Timeout", "trace-1"));
        ConsumerRecord<String, String> record = new ConsumerRecord<>("log-events", 0, 0, "order-service", json);

        consumer.consume(record);

        verify(logEventService).save(any(LogEventRequest.class));
        verify(counter, never()).increment();
    }

    @Test
    void consume_validMessage_clearsMdcAfterProcessing() throws Exception {
        String json = objectMapper.writeValueAsString(
                new LogEventRequest("INFO", "auth-service", "Login", "trace-abc"));
        ConsumerRecord<String, String> record = new ConsumerRecord<>("log-events", 0, 0, "auth-service", json);

        consumer.consume(record);

        assertNull(MDC.get("traceId"), "MDC must be cleared in finally block to avoid leaking into next message on this thread");
    }

    @Test
    void consume_invalidJson_routesToDlqAndIncrementsCounter() {
        ConsumerRecord<String, String> record = new ConsumerRecord<>("log-events", 0, 0, "key", "not-valid-json{{{");

        consumer.consume(record);

        verify(kafkaTemplate).send(anyString(), eq("key"), eq("not-valid-json{{{"));
        verify(counter).increment();
        verify(logEventService, never()).save(any());
    }

    @Test
    void consume_saveThrows_routesToDlqAndClearsMdc() throws Exception {
        String json = objectMapper.writeValueAsString(
                new LogEventRequest("ERROR", "payment-service", "DB timeout", "trace-2"));
        ConsumerRecord<String, String> record = new ConsumerRecord<>("log-events", 0, 0, "payment-service", json);
        doThrow(new RuntimeException("DB unavailable")).when(logEventService).save(any());

        consumer.consume(record);

        verify(kafkaTemplate).send(anyString(), eq("payment-service"), eq(json));
        verify(counter).increment();
        assertNull(MDC.get("traceId"), "MDC must be cleared even when save() throws");
    }
}
