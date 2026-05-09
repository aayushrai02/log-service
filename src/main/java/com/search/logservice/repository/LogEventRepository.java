package com.search.logservice.repository;

import com.search.logservice.model.LogEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LogEventRepository extends JpaRepository<LogEvent, String> {

    List<LogEvent> findTop100ByOrderByTimestampDesc();
}
