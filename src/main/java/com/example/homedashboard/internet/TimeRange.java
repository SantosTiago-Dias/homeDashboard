package com.example.homedashboard.internet;

import java.time.Duration;

/** The ranges the chart offers, each with a bucket size that gives 120 to 170 points. */
enum TimeRange {
    HOUR(Duration.ofHours(1), Duration.ofSeconds(30)),
    DAY(Duration.ofHours(24), Duration.ofMinutes(10)),
    WEEK(Duration.ofDays(7), Duration.ofHours(1));

    final Duration length;
    final Duration bucket;

    TimeRange(Duration length, Duration bucket) {
        this.length = length;
        this.bucket = bucket;
    }
}
