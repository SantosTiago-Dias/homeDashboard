package com.example.homedashboard.server;

/** computer is null when the values come from inside Docker instead of from the agent. */
public record ServerStatus(String computer, double cpuPercent, int cpuThreads,
                           long memoryUsedBytes, long memoryTotalBytes,
                           long diskUsedBytes, long diskTotalBytes, Long uptimeSeconds) {
}
