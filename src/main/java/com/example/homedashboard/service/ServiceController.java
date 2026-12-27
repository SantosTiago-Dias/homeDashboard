package com.example.homedashboard.service;

import com.example.homedashboard.service.ServiceCheckRepository.Check;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/services")
class ServiceController {

    private static final int RECENT_CHECKS = 30;

    record CheckView(Instant checkedAt, boolean online, Integer responseMs, String detail) {
    }

    /** Recent checks are newest first. Uptime covers the last 24 hours and is null before the first check. */
    record ServiceView(long id, String name, String url, String checkUrl, String category, String description,
                       Double uptimePercent, List<CheckView> recentChecks) {
    }

    private final LabServiceRepository services;
    private final ServiceCheckRepository checks;
    private final ServiceMonitor monitor;

    ServiceController(LabServiceRepository services, ServiceCheckRepository checks, ServiceMonitor monitor) {
        this.services = services;
        this.checks = checks;
        this.monitor = monitor;
    }

    @GetMapping
    List<ServiceView> list() {
        var recent = checks.findRecent(RECENT_CHECKS);
        var uptime = checks.uptimePercent(Duration.ofHours(24));
        return services.findAll(Sort.by("category", "name", "id")).stream()
                .map(s -> new ServiceView(s.getId(), s.getName(), s.getUrl(), s.getCheckUrl(), s.getCategory(),
                        s.getDescription(), uptime.get(s.getId()),
                        recent.getOrDefault(s.getId(), List.of()).stream().map(ServiceController::view).toList()))
                .toList();
    }

    /** Checks the new service before answering, so its status shows straight away. */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    void create(@Valid @RequestBody ServiceForm form) {
        monitor.check(services.save(new LabService(form)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void update(@PathVariable long id, @Valid @RequestBody ServiceForm form) {
        LabService service = services.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "That service no longer exists."));
        service.update(form);
        monitor.check(services.save(service));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable long id) {
        services.deleteById(id);
        monitor.forget(id);
    }

    private static CheckView view(Check check) {
        return new CheckView(check.checkedAt(), check.online(), check.responseMs(), check.detail());
    }
}
