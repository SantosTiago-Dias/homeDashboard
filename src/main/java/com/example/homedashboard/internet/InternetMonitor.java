package com.example.homedashboard.internet;

import com.example.homedashboard.errorlog.ErrorLog;
import com.example.homedashboard.errorlog.ErrorSource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
class InternetMonitor {

    private static final Duration KEEP = Duration.ofDays(30);

    private final InternetProbe probe;
    private final InternetRepository repository;
    private final ErrorLog errors;

    InternetMonitor(InternetProbe probe, InternetRepository repository, ErrorLog errors) {
        this.probe = probe;
        this.repository = repository;
        this.errors = errors;
    }

    @Scheduled(fixedRateString = "${app.monitoring.internet-check-interval}")
    void measureLatency() throws InterruptedException {
        Integer latency = probe.latency().orElse(null);
        repository.saveSample(latency);
        if (latency == null) {
            errors.outageStarted("internet", ErrorSource.INTERNET, "The internet is down",
                    "Neither Cloudflare nor Google could be reached.");
        } else {
            errors.outageEnded("internet");
        }
    }

    @Scheduled(fixedDelayString = "24h")
    void cleanUp() {
        repository.deleteOlderThan(KEEP);
    }
}
