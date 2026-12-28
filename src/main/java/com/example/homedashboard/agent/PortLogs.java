package com.example.homedashboard.agent;

/** The latest log lines of whatever uses a port, as answered by agent/agent.py. */
record PortLogs(String name, String source, String text) {
}
