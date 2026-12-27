package com.example.homedashboard.server;

import com.sun.management.OperatingSystemMXBean;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Reads the status of the machine the backend runs on. /proc is not separated per container, so
 * from inside Docker it still describes the Docker host. On Docker Desktop that host is its Linux VM.
 */
@Component
class ServerStatusReader {

    private final OperatingSystemMXBean os =
            (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();

    ServerStatus read() {
        long memoryTotal = os.getTotalMemorySize();
        long memoryAvailable = os.getFreeMemorySize();
        Long uptime = null;
        try {
            if (Files.isReadable(Path.of("/proc/meminfo"))) {
                // MemAvailable counts caches as free, which matches what the machine can really use.
                Map<String, Long> memory = readMemInfo();
                memoryTotal = memory.get("MemTotal");
                memoryAvailable = memory.get("MemAvailable");
                uptime = (long) Double.parseDouble(Files.readString(Path.of("/proc/uptime")).split(" ")[0]);
            }
        } catch (IOException ex) {
            // Keep the values reported by the JVM.
        }
        File disk = new File("/");
        return new ServerStatus(
                null,
                Math.max(0, os.getCpuLoad()) * 100,
                os.getAvailableProcessors(),
                memoryTotal - memoryAvailable,
                memoryTotal,
                disk.getTotalSpace() - disk.getUsableSpace(),
                disk.getTotalSpace(),
                uptime);
    }

    private static Map<String, Long> readMemInfo() throws IOException {
        Map<String, Long> values = new HashMap<>();
        for (String line : Files.readAllLines(Path.of("/proc/meminfo"))) {
            String[] parts = line.split(":?\\s+");
            if (parts.length == 3) {
                values.put(parts[0], Long.parseLong(parts[1]) * 1024);
            }
        }
        return values;
    }
}
