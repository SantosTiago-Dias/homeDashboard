package com.example.homedashboard.errorlog;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

/** Everything that went wrong, from all sources, kept for 30 days. */
@Repository
public class ErrorLog {

    record Entry(long id, ErrorSource source, String message, String detail,
                 Instant startedAt, boolean ongoing, Instant endedAt) {
    }

    private static final Duration KEEP = Duration.ofDays(30);
    private static final int MAX_MESSAGE = 300;
    private static final int MAX_DETAIL = 8000;

    private final JdbcClient jdbc;

    ErrorLog(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Records an error that happened at one moment. With a key, the same event is only stored once. */
    public void add(ErrorSource source, String message, String detail, Instant at, String key) {
        insert(source, message, detail, at, false, key);
    }

    /** Records that something stopped working. Calling it again while it is still down changes nothing. */
    public void outageStarted(String key, ErrorSource source, String message, String detail) {
        insert(source, message, detail, Instant.now(), true, key);
    }

    /** Does nothing if there was no outage. */
    public void outageEnded(String key) {
        jdbc.sql("""
                        UPDATE error_entry SET ongoing = false, ended_at = now(), event_key = NULL
                        WHERE event_key = :key AND ongoing
                        """)
                .param("key", key)
                .update();
    }

    private void insert(ErrorSource source, String message, String detail, Instant at, boolean ongoing, String key) {
        jdbc.sql("""
                        INSERT INTO error_entry (source, message, detail, started_at, ongoing, event_key)
                        VALUES (:source, :message, CAST(:detail AS TEXT), :at, :ongoing, CAST(:key AS VARCHAR))
                        ON CONFLICT (event_key) DO NOTHING
                        """)
                .param("source", source.name())
                .param("message", clean(message, MAX_MESSAGE))
                .param("detail", clean(detail, MAX_DETAIL))
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("ongoing", ongoing)
                .param("key", key)
                .update();
    }

    /** PostgreSQL cannot store the zero character, which some Windows events contain. */
    private static String clean(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        String cleaned = text.replace("\0", "").strip();
        return cleaned.length() <= maxLength ? cleaned : cleaned.substring(0, maxLength - 1) + "…";
    }

    /** Ongoing outages first, then newest first. */
    List<Entry> latest(int limit) {
        return jdbc.sql("""
                        SELECT * FROM error_entry WHERE NOT cleared
                        ORDER BY ongoing DESC, started_at DESC LIMIT :limit
                        """)
                .param("limit", limit)
                .query((rs, row) -> {
                    Timestamp ended = rs.getTimestamp("ended_at");
                    return new Entry(rs.getLong("id"), ErrorSource.valueOf(rs.getString("source")),
                            rs.getString("message"), rs.getString("detail"),
                            rs.getTimestamp("started_at").toInstant(), rs.getBoolean("ongoing"),
                            ended == null ? null : ended.toInstant());
                })
                .list();
    }

    /** Outages that are still going on stay visible. */
    void clear() {
        jdbc.sql("UPDATE error_entry SET cleared = true WHERE NOT ongoing AND NOT cleared").update();
    }

    @Scheduled(fixedDelayString = "24h")
    void cleanUp() {
        jdbc.sql("DELETE FROM error_entry WHERE NOT ongoing AND started_at < :limit")
                .param("limit", Instant.now().minus(KEEP).atOffset(ZoneOffset.UTC))
                .update();
    }
}
