package com.example.homedashboard.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Background checks can be switched off with app.monitoring.enabled=false (the tests do this). */
@Configuration
@EnableScheduling
@ConditionalOnProperty("app.monitoring.enabled")
class SchedulingConfig {
}
