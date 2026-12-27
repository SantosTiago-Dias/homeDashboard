package com.example.homedashboard.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("app.monitoring")
public record MonitoringProperties(
        boolean enabled,
        Duration serviceCheckInterval,
        Duration internetCheckInterval,
        String localhostAlias) {
}
