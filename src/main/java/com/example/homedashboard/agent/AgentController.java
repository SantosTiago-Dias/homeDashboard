package com.example.homedashboard.agent;

import com.example.homedashboard.agent.AgentReport.Port;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    private final PortRepository ports;
    private final PortLogClient logs;
    private final byte[] token;

    AgentController(PortRepository ports, PortLogClient logs, @Value("${app.agent-token}") String token) {
        this.ports = ports;
        this.logs = logs;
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
        ports.replaceAll(report.ports());
    }

    /** Administrators only: a list of open ports is useful to an attacker. */
    @GetMapping("/api/ports")
    @PreAuthorize("hasRole('ADMIN')")
    List<Port> ports() {
        return ports.findAll();
    }

    /** Administrators only: logs can contain addresses, user names and secrets. */
    @GetMapping("/api/ports/{port}/logs")
    @PreAuthorize("hasRole('ADMIN')")
    PortLogs logs(@PathVariable int port) {
        return logs.read(port);
    }
}
