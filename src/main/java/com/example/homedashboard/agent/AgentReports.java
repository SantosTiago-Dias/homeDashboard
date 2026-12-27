package com.example.homedashboard.agent;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** Remembers the latest report. Older ones are dropped: this describes the present moment only. */
@Component
public class AgentReports {

    private static final Duration MAX_AGE = Duration.ofMinutes(1);

    private record Received(AgentReport report, Instant at) {
    }

    private volatile Received latest;

    void save(AgentReport report) {
        latest = new Received(report, Instant.now());
    }

    /** Empty if the agent is not running. */
    public Optional<AgentReport> current() {
        return Optional.ofNullable(latest)
                .filter(received -> received.at().isAfter(Instant.now().minus(MAX_AGE)))
                .map(Received::report);
    }
}
