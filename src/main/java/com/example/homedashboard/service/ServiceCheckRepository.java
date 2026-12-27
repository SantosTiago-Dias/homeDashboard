package com.example.homedashboard.service;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Check results are plain time-series rows, so they use SQL directly instead of JPA entities. */
@Repository
class ServiceCheckRepository {

    record Check(long serviceId, Instant checkedAt, boolean online, Integer responseMs, String detail) {
    }

    private record Uptime(long serviceId, double percent) {
    }

    private final JdbcClient jdbc;

    ServiceCheckRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Saves a result. Returns false if the service was deleted while it was being checked. */
    boolean save(long serviceId, HealthChecker.Result result) {
        return jdbc.sql("""
                        INSERT INTO service_check (service_id, checked_at, online, response_ms, detail)
                        SELECT id, now(), :online, CAST(:responseMs AS INTEGER), CAST(:detail AS VARCHAR)
                        FROM lab_service WHERE id = :serviceId
                        """)
                .param("serviceId", serviceId)
                .param("online", result.online())
                .param("responseMs", result.responseMs())
                .param("detail", result.detail())
                .update() > 0;
    }

    /** The latest checks of every service, newest first. */
    Map<Long, List<Check>> findRecent(int perService) {
        return jdbc.sql("""
                        SELECT c.service_id, c.checked_at, c.online, c.response_ms, c.detail
                        FROM lab_service s
                        CROSS JOIN LATERAL (
                            SELECT * FROM service_check
                            WHERE service_id = s.id
                            ORDER BY checked_at DESC
                            LIMIT :limit
                        ) c
                        ORDER BY c.service_id, c.checked_at DESC
                        """)
                .param("limit", perService)
                .query((rs, row) -> new Check(
                        rs.getLong("service_id"),
                        rs.getTimestamp("checked_at").toInstant(),
                        rs.getBoolean("online"),
                        (Integer) rs.getObject("response_ms"),
                        rs.getString("detail")))
                .list().stream()
                .collect(Collectors.groupingBy(Check::serviceId));
    }

    Map<Long, Double> uptimePercent(Duration window) {
        return jdbc.sql("""
                        SELECT service_id, 100.0 * count(*) FILTER (WHERE online) / count(*) AS percent
                        FROM service_check WHERE checked_at > :since GROUP BY service_id
                        """)
                .param("since", Instant.now().minus(window).atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new Uptime(rs.getLong("service_id"), rs.getDouble("percent")))
                .list().stream()
                .collect(Collectors.toMap(Uptime::serviceId, Uptime::percent));
    }

    void deleteOlderThan(Duration age) {
        jdbc.sql("DELETE FROM service_check WHERE checked_at < :limit")
                .param("limit", Instant.now().minus(age).atOffset(ZoneOffset.UTC))
                .update();
    }
}
