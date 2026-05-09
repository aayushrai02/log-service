package com.search.logservice.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.elasticsearch.core.query.HighlightQuery;
import org.springframework.data.elasticsearch.core.query.highlight.Highlight;
import org.springframework.data.elasticsearch.core.query.highlight.HighlightField;
import org.springframework.stereotype.Service;

import com.search.logservice.kafka.LogEventProducer;
import com.search.logservice.model.LogEvent;
import com.search.logservice.model.LogEventDocument;
import com.search.logservice.model.LogEventRequest;
import com.search.logservice.model.LogSearchResult;
import com.search.logservice.model.PagedResponse;
import com.search.logservice.repository.LogEventRepository;

import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.json.JsonData;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

@Service
public class LogEventService {

    private final LogEventRepository logEventRepository;
    private final ElasticsearchIndexer elasticsearchIndexer;
    private final LogEventProducer logEventProducer;
    private final ElasticsearchOperations elasticsearchOperations;
    private final Counter ingestCounter;

    public LogEventService(LogEventRepository logEventRepository,
                           ElasticsearchIndexer elasticsearchIndexer,
                           LogEventProducer logEventProducer,
                           ElasticsearchOperations elasticsearchOperations,
                           MeterRegistry meterRegistry) {
        this.logEventRepository = logEventRepository;
        this.elasticsearchIndexer = elasticsearchIndexer;
        this.logEventProducer = logEventProducer;
        this.elasticsearchOperations = elasticsearchOperations;
        this.ingestCounter = meterRegistry.counter("log.ingest.total");
    }

    // Called by the REST endpoint — publishes to Kafka, does NOT write directly to storage
    public void publish(LogEventRequest request) {
        logEventProducer.publish(request);
        ingestCounter.increment();
    }

    // Called by the Kafka consumer — saves to H2 and indexes to Elasticsearch
    public void save(LogEventRequest request) {
        LogEvent entity = new LogEvent(
                request.getLevel(),
                request.getService(),
                request.getMessage(),
                request.getTraceId()
        );
        LogEvent saved = logEventRepository.save(entity);

        LogEventDocument doc = new LogEventDocument(
                computeDocId(request.getTraceId(), request.getService(), request.getLevel(), request.getMessage()),
                saved.getTimestamp(),
                saved.getLevel(),
                saved.getService(),
                saved.getMessage(),
                saved.getTraceId()
        );

        // Circuit breaker handles ES failures — H2 save above is already committed
        elasticsearchIndexer.index(doc);
    }

    // Returns last 100 logs from H2, newest first
    public List<LogEvent> findRecent() {
        return logEventRepository.findTop100ByOrderByTimestampDesc();
    }

    // Full-text + filter search against Elasticsearch with pagination, sorting, and highlights
    public PagedResponse<LogSearchResult> search(String keyword, String level, String service,
                                                  String traceId, String from, String to,
                                                  int page, int size, String sort) {
        BoolQuery.Builder boolBuilder = new BoolQuery.Builder();

        if (keyword != null && !keyword.isBlank()) {
            boolBuilder.must(Query.of(q -> q.match(m -> m.field("message").query(keyword))));
        }
        if (level != null && !level.isBlank()) {
            boolBuilder.filter(Query.of(q -> q.term(t -> t.field("level").value(level.toUpperCase()))));
        }
        if (service != null && !service.isBlank()) {
            boolBuilder.filter(Query.of(q -> q.term(t -> t.field("service").value(service))));
        }
        if (traceId != null && !traceId.isBlank()) {
            boolBuilder.filter(Query.of(q -> q.term(t -> t.field("traceId").value(traceId))));
        }
        if (from != null || to != null) {
            final String fromVal = from;
            final String toVal = to;
            boolBuilder.filter(Query.of(q -> q.range(r -> {
                r = r.field("timestamp");
                if (fromVal != null) r = r.gte(JsonData.of(fromVal));
                if (toVal != null) r = r.lte(JsonData.of(toVal));
                return r;
            })));
        }

        Sort.Direction direction = "asc".equalsIgnoreCase(sort) ? Sort.Direction.ASC : Sort.Direction.DESC;
        HighlightQuery highlightQuery = new HighlightQuery(
                new Highlight(List.of(new HighlightField("message"))),
                LogEventDocument.class
        );

        NativeQuery query = NativeQuery.builder()
                .withQuery(q -> q.bool(boolBuilder.build()))
                .withHighlightQuery(highlightQuery)
                .withPageable(PageRequest.of(page, size, Sort.by(direction, "timestamp")))
                .build();

        SearchHits<LogEventDocument> hits = elasticsearchOperations.search(query, LogEventDocument.class);

        List<LogSearchResult> results = hits.stream()
                .map(hit -> new LogSearchResult(hit.getContent(), hit.getHighlightField("message")))
                .collect(Collectors.toList());

        return new PagedResponse<>(results, page, size, hits.getTotalHits());
    }

    // Deterministic ES document ID — prevents duplicate indexing on consumer retry.
    // Same event (same traceId + content) always maps to the same doc ID, so ES upserts
    // rather than creating a duplicate.
    private String computeDocId(String traceId, String service, String level, String message) {
        try {
            String input = nullToEmpty(traceId) + "|" + nullToEmpty(service) + "|"
                    + nullToEmpty(level) + "|" + nullToEmpty(message);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, 32);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is guaranteed by the JVM spec — this branch is unreachable
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private String nullToEmpty(String s) {
        return s != null ? s : "";
    }
}
