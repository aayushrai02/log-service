package com.search.logservice.kafka;

import com.search.logservice.model.LogEventRequest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class LogEventProducer {

    private static final Logger LOGGER = LoggerFactory.getLogger(LogEventProducer.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Value("${app.kafka.topic}")
    private String topic;

    public LogEventProducer(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publish(LogEventRequest request) {
        try {
            String json = objectMapper.writeValueAsString(request);
            kafkaTemplate.send(topic, request.getService(), json);
            LOGGER.info("Published log event from service '{}' with level '{}'", request.getService(), request.getLevel());
        } catch (JsonProcessingException e) {
            LOGGER.error("Failed to serialize log event: {}", e.getMessage());
        }
    }
}
