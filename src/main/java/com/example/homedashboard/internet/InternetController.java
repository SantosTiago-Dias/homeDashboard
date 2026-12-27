package com.example.homedashboard.internet;

import com.example.homedashboard.internet.InternetRepository.LatencyPoint;
import com.example.homedashboard.internet.InternetRepository.Sample;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/internet")
class InternetController {

    /** latest is null until the first measurement. */
    record InternetView(Sample latest, long bucketSeconds, List<LatencyPoint> latency) {
    }

    private final InternetRepository repository;

    InternetController(InternetRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    InternetView get(@RequestParam(defaultValue = "HOUR") TimeRange range) {
        return new InternetView(repository.latestSample().orElse(null), range.bucket.toSeconds(),
                repository.latency(range));
    }
}
