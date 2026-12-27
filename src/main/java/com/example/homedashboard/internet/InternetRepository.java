package com.example.homedashboard.internet;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

@Repository
class InternetRepository {

    /** latencyMs is null if every attempt in the bucket failed. */
    record LatencyPoint(Instant time, Double latencyMs, int failed, int total) {
    }

    record Sample(Instant time, Integer latencyMs) {
    }

    private final JdbcClient jdbc;

    InternetRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void saveSample(Integer latencyMs) {
        jdbc.sql("INSERT INTO internet_sample (measured_at, latency_ms) VALUES (now(), CAST(:latency AS INTEGER))")
                .param("latency", latencyMs)
                .update();
    }

    Optional<Sample> latestSample() {
        return jdbc.sql("SELECT measured_at, latency_ms FROM internet_sample ORDER BY measured_at DESC LIMIT 1")
                .query((rs, row) -> new Sample(
                        rs.getTimestamp("measured_at").toInstant(), (Integer) rs.getObject("latency_ms")))
                .optional();
    }

    List<LatencyPoint> latency(TimeRange range) {
        return jdbc.sql("""
                        SELECT date_bin(make_interval(secs => :bucket), measured_at, TIMESTAMPTZ '2000-01-01') AS bucket,
                               avg(latency_ms)::float8 AS latency,
                               count(*) FILTER (WHERE latency_ms IS NULL) AS failed,
                               count(*) AS total
                        FROM internet_sample
                        WHERE measured_at > :since
                        GROUP BY bucket ORDER BY bucket
                        """)
                .param("bucket", range.bucket.toSeconds())
                .param("since", ago(range.length))
                .query((rs, row) -> new LatencyPoint(
                        rs.getTimestamp("bucket").toInstant(),
                        (Double) rs.getObject("latency"),
                        rs.getInt("failed"),
                        rs.getInt("total")))
                .list();
    }

    void deleteOlderThan(Duration age) {
        jdbc.sql("DELETE FROM internet_sample WHERE measured_at < :limit").param("limit", ago(age)).update();
    }

    private static OffsetDateTime ago(Duration duration) {
        return Instant.now().minus(duration).atOffset(ZoneOffset.UTC);
    }
}
