package com.example.homedashboard.server;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ServerController {

    private final ServerStatusReader reader;

    ServerController(ServerStatusReader reader) {
        this.reader = reader;
    }

    @GetMapping("/api/server")
    ServerStatus status() {
        return reader.read();
    }
}
