package com.search.logservice.repository;

import com.search.logservice.model.LogEventDocument;
import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;

public interface LogEventSearchRepository extends ElasticsearchRepository<LogEventDocument, String> {
}
