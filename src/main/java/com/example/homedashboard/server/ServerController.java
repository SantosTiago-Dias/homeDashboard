package com.example.homedashboard.server;

import com.example.homedashboard.agent.AgentReport;
import com.example.homedashboard.agent.AgentReports;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ServerController {

    private final ServerStatusReader reader;
    private final AgentReports reports;

    ServerController(ServerStatusReader reader, AgentReports reports) {
        this.reader = reader;
        this.reports = reports;
    }

    /** The real computer if the agent is running, otherwise what can be seen from inside Docker. */
    @GetMapping("/api/server")
    ServerStatus status() {
        return reports.current().map(AgentReport::server).orElseGet(reader::read);
    }
}
