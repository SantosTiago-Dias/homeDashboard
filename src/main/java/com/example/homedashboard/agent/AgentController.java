package com.example.homedashboard.agent;

import com.example.homedashboard.agent.AgentReport.MainInternet;
import com.example.homedashboard.agent.AgentReport.Program;
import com.example.homedashboard.agent.AgentReport.WindowsError;
import com.example.homedashboard.errorlog.ErrorLog;
import com.example.homedashboard.errorlog.ErrorSource;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

@RestController
class AgentController {

    /** computer is null while the agent is not running. */
    record NetworkView(String computer, MainInternet internet, List<Program> programs) {
    }

    private final AgentReports reports;
    private final ErrorLog errors;
    private final byte[] token;

    AgentController(AgentReports reports, ErrorLog errors, @Value("${app.agent-token}") String token) {
        this.reports = reports;
        this.errors = errors;
        this.token = token.getBytes(StandardCharsets.UTF_8);
    }

    /** The agent has no user account; it proves itself with the token from .env. */
    @PostMapping("/api/agent/report")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void report(@RequestHeader(name = "X-Agent-Token", defaultValue = "") String sentToken,
                @Valid @RequestBody AgentReport report) {
        if (token.length == 0 || !MessageDigest.isEqual(token, sentToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Wrong agent token.");
        }
        reports.save(report);
        if (report.errors() != null) {
            report.errors().forEach(this::save);
        }
    }

    private void save(WindowsError error) {
        // Without a leading clock time such as [11:49:43:177], repeats of an error get the same title.
        String firstLine = error.message().replaceFirst("^\\s*\\[\\d+:\\d+:\\d+[:.,]?\\d*]\\s*", "").strip().lines().findFirst().orElse("Error without a description");
        errors.add(ErrorSource.COMPUTER, error.program() + ": " + firstLine,
                error.message() + "\n\nWindows log: " + error.log(), error.time(),
                "windows:%s:%d:%d".formatted(error.log(), error.id(), error.time().getEpochSecond()));
    }

    /** Administrators only: a list of open ports is useful to an attacker. */
    @GetMapping("/api/network")
    @PreAuthorize("hasRole('ADMIN')")
    NetworkView network() {
        return reports.current()
                .map(report -> new NetworkView(report.server().computer(), report.internet(), report.programs()))
                .orElse(new NetworkView(null, null, List.of()));
    }
}
