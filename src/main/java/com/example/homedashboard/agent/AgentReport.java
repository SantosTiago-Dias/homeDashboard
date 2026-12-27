package com.example.homedashboard.agent;

import com.example.homedashboard.server.ServerStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;

/** What agent/agent.ps1 sends. */
public record AgentReport(
        @NotNull ServerStatus server,
        MainInternet internet,
        @NotNull List<@Valid @NotNull Program> programs,
        List<@Valid @NotNull WindowsError> errors) {

    /** An error from the Windows event log. The id is unique within its log ("System" or "Application"). */
    public record WindowsError(@NotNull String log, long id, @NotNull String program, @NotNull String message,
                               @NotNull Instant time) {
    }

    /** The connection used for the internet. Rates are null in the agent's first report. */
    public record MainInternet(String adapter, String address, String gateway,
                               Long receiveBytesPerSecond, Long sendBytesPerSecond) {
    }

    /** system marks parts of Windows itself. */
    public record Program(@NotNull String name, boolean system, int internetConnections,
                          @NotNull List<@NotNull Port> ports) {
    }

    /** container is set for ports published by Docker; clients are the addresses connected right now. */
    public record Port(int port, String container, boolean openToNetwork, List<String> clients) {
    }
}
