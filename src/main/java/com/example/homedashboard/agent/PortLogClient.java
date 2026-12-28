package com.example.homedashboard.agent;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.net.http.HttpClient;
import java.time.Duration;

/** Asks the port-logs container for the logs of a port. */
@Component
class PortLogClient {

    private final RestClient client;
    private final String token;

    PortLogClient(@Value("${app.port-logs-url}") String url, @Value("${app.agent-token}") String token) {
        var http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5)).build();
        var requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(Duration.ofSeconds(30));
        this.client = RestClient.builder().baseUrl(url).requestFactory(requests).build();
        this.token = token;
    }

    PortLogs read(int port) {
        try {
            return client.get().uri("/logs/{port}", port).header("X-Agent-Token", token)
                    .retrieve().body(PortLogs.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Nothing uses this port now.");
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Can't read the logs. Check that the port-logs container is running and AGENT_TOKEN is set in .env.", ex);
        }
    }
}
