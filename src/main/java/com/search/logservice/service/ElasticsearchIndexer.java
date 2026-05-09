package com.search.logservice.service;

import com.search.logservice.model.LogEventDocument;
import com.search.logservice.repository.LogEventSearchRepository;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ElasticsearchIndexer {

    private static final Logger log = LoggerFactory.getLogger(ElasticsearchIndexer.class);

    private final LogEventSearchRepository repository;
    private final Counter esFailureCounter;

    public ElasticsearchIndexer(LogEventSearchRepository repository, MeterRegistry meterRegistry) {
        this.repository = repository;
        this.esFailureCounter = meterRegistry.counter("log.es.indexing.failures");
    }

    @CircuitBreaker(name = "elasticsearch", fallbackMethod = "handleFallback")
    public void index(LogEventDocument doc) {
        repository.save(doc);
    }

    // Called automatically by Resilience4j when the circuit is open or the call fails.
    // H2 has already saved successfully at this point — we log and move on.
    private void handleFallback(LogEventDocument doc, Exception ex) {
        esFailureCounter.increment();
        log.warn("Elasticsearch circuit breaker open — skipping index for doc {}: {}", doc.getId(), ex.getMessage());
    }
}
