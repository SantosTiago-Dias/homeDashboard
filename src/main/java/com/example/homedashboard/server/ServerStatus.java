package com.example.homedashboard.server;

/** uptimeSeconds is null where it cannot be read. */
record ServerStatus(double cpuPercent, int cpuThreads, long memoryUsedBytes, long memoryTotalBytes,
                    long diskUsedBytes, long diskTotalBytes, Long uptimeSeconds) {
}
