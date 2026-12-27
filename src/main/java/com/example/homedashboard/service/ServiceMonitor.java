package com.example.homedashboard.service;

import com.example.homedashboard.errorlog.ErrorLog;
import com.example.homedashboard.errorlog.ErrorSource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.Executors;

/** Checks every service on a schedule and cleans up old results. */
@Component
class ServiceMonitor {

    private static final Duration KEEP = Duration.ofDays(7);

    private final LabServiceRepository services;
    private final ServiceCheckRepository checks;
    private final HealthChecker checker;
    private final ErrorLog errors;

    ServiceMonitor(LabServiceRepository services, ServiceCheckRepository checks, HealthChecker checker,
                   ErrorLog errors) {
        this.services = services;
        this.checks = checks;
        this.checker = checker;
        this.errors = errors;
    }

    @Scheduled(fixedDelayString = "${app.monitoring.service-check-interval}")
    void checkAll() {
        // One virtual thread each, so one slow service does not delay the others.
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            services.findAll().forEach(service -> executor.execute(() -> check(service)));
        }
    }

    void check(LabService service) {
        HealthChecker.Result result = checker.check(service.addressToCheck());
        boolean stillExists = checks.save(service.getId(), result);
        if (result.online()) {
            errors.outageEnded(outageKey(service.getId()));
        } else if (stillExists) {
            errors.outageStarted(outageKey(service.getId()), ErrorSource.SERVICE,
                    service.getName() + " is offline", result.detail() + "\nChecked " + service.addressToCheck());
        }
    }

    /** A deleted service is not checked any more, so its outage would never end by itself. */
    void forget(long serviceId) {
        errors.outageEnded(outageKey(serviceId));
    }

    private static String outageKey(long serviceId) {
        return "service:" + serviceId;
    }

    @Scheduled(fixedDelayString = "24h")
    void cleanUp() {
        checks.deleteOlderThan(KEEP);
    }
}
