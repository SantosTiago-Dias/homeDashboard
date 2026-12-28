package com.example.homedashboard.agent;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** What agent/agent.py sends. */
record AgentReport(@NotNull List<@Valid @NotNull Port> ports) {

    /** An open port of this computer. The container is the program name if the port does not belong to Docker. */
    record Port(@NotBlank String container, @Min(1) @Max(65535) int port, boolean openToNetwork) {
    }
}
