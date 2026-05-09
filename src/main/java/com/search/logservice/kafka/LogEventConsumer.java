package com.search.logservice.kafka;

import com.search.logservice.model.LogEventRequest;
import com.search.logservice.service.LogEventService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class LogEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(LogEventConsumer.class);

    private final LogEventService logEventService;
    private final ObjectMapper objectMapper;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final Counter failureCounter;

    @Value("${app.kafka.dlq-topic}")
    private String dlqTopic;

    public LogEventConsumer(LogEventService logEventService,
                            ObjectMapper objectMapper,
                            KafkaTemplate<String, String> kafkaTemplate,
                            MeterRegistry meterRegistry) {
        this.logEventService = logEventService;
        this.objectMapper = objectMapper;
        this.kafkaTemplate = kafkaTemplate;
        this.failureCounter = meterRegistry.counter("log.consumer.failures");
    }

    @KafkaListener(topics = "${app.kafka.topic}", groupId = "${spring.kafka.consumer.group-id}", concurrency = "3")
    public void consume(ConsumerRecord<String, String> record) {
        try {
            LogEventRequest request = objectMapper.readValue(record.value(), LogEventRequest.class);
            MDC.put("traceId", request.getTraceId() != null ? request.getTraceId() : "unknown");
            logEventService.save(request);
            log.info("Indexed log event — service: {}, level: {}", request.getService(), request.getLevel());
        } catch (JsonProcessingException e) {
            log.error("Failed to deserialize log event, routing to DLQ: {}", e.getMessage());
            failureCounter.increment();
            kafkaTemplate.send(dlqTopic, record.key(), record.value());
        } catch (Exception e) {
            log.error("Failed to process log event, routing to DLQ: {}", e.getMessage());
            failureCounter.increment();
            kafkaTemplate.send(dlqTopic, record.key(), record.value());
        } finally {
            MDC.clear();
        }
    }
}
