package com.example.homedashboard.internet;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/** Measures the connection against public endpoints. */
@Component
class InternetProbe {

    /** Two unrelated providers, so one of them being down does not look like an outage at home. */
    private static final List<URI> LATENCY_TARGETS = List.of(
            URI.create("https://www.cloudflare.com/cdn-cgi/trace"),
            URI.create("https://www.google.com/generate_204"));

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();

    /** The round trip in milliseconds, or empty if nothing could be reached. */
    Optional<Integer> latency() throws InterruptedException {
        for (URI target : LATENCY_TARGETS) {
            try {
                // The first request opens the connection; only the second is a plain round trip.
                ping(target);
                return Optional.of(ping(target));
            } catch (IOException ex) {
                // Try the next target; if all fail the internet counts as unreachable.
            }
        }
        return Optional.empty();
    }

    private int ping(URI target) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(target).timeout(Duration.ofSeconds(4)).build();
        long start = System.nanoTime();
        http.send(request, BodyHandlers.discarding());
        return (int) Math.round(secondsSince(start) * 1000);
    }

    private static double secondsSince(long start) {
        return (System.nanoTime() - start) / 1_000_000_000.0;
    }
}
