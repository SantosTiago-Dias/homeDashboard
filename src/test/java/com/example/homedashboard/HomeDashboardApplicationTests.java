package com.example.homedashboard;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.net.InetSocketAddress;
import java.net.ServerSocket;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs the whole API against a real PostgreSQL started by Testcontainers. Docker must be running. */
@SpringBootTest(properties = {"app.monitoring.enabled=false", "app.agent-token=test-token",
        "app.port-logs-url=http://127.0.0.1:18090"})
@AutoConfigureMockMvc
class HomeDashboardApplicationTests {

    @TestConfiguration
    static class Database {
        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:18-alpine");
        }
    }

    private static final String PASSWORD = "a-long-password";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcClient jdbc;

    MockHttpSession admin;

    @BeforeEach
    void setUpAdmin() throws Exception {
        jdbc.sql("TRUNCATE app_user, lab_service, service_check, internet_sample, error_entry, container_port").update();
        mvc.perform(json(post("/api/auth/setup"), credentials("Admin"))).andExpect(status().isCreated());
        admin = login("admin");
    }

    @Test
    void setupOnlyWorksOnce() throws Exception {
        mvc.perform(json(post("/api/auth/setup"), credentials("intruder"))).andExpect(status().isConflict());
        mvc.perform(get("/api/auth/state")).andExpect(jsonPath("$.setupRequired").value(false));
    }

    @Test
    void wrongPasswordAndAnonymousRequestsAreRejected() throws Exception {
        mvc.perform(post("/api/auth/login").param("username", "admin").param("password", "nope").with(csrf()))
                .andExpect(status().isUnauthorized());
        for (String path : new String[]{"/api/services", "/api/internet", "/api/server", "/api/users"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void changesWithoutCsrfTokenAreRejected() throws Exception {
        mvc.perform(post("/api/services").session(admin).contentType(MediaType.APPLICATION_JSON)
                .content(service("NAS", "http://nas", ""))).andExpect(status().isForbidden());
    }

    @Test
    void membersCanViewButNotChange() throws Exception {
        mvc.perform(json(post("/api/users").session(admin), credentials("guest"))).andExpect(status().isCreated());
        MockHttpSession guest = login("guest");

        mvc.perform(get("/api/services").session(guest)).andExpect(status().isOk());
        mvc.perform(json(post("/api/services").session(guest), service("NAS", "http://nas", "")))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/services/1").session(guest).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get("/api/ports").session(guest)).andExpect(status().isForbidden());
        mvc.perform(get("/api/ports/22/logs").session(guest)).andExpect(status().isForbidden());
        mvc.perform(get("/api/errors").session(guest)).andExpect(status().isForbidden());
        mvc.perform(get("/api/users").session(guest)).andExpect(status().isForbidden());
    }

    @Test
    void removingAPersonEndsTheirSession() throws Exception {
        mvc.perform(json(post("/api/users").session(admin), credentials("guest"))).andExpect(status().isCreated());
        MockHttpSession guest = login("guest");
        long id = jdbc.sql("SELECT id FROM app_user WHERE username = 'guest'").query(Long.class).single();

        mvc.perform(delete("/api/users/" + id).session(admin).with(csrf())).andExpect(status().isNoContent());

        mvc.perform(get("/api/services").session(guest)).andExpect(status().isUnauthorized());
    }

    @Test
    void newServiceIsCheckedImmediately() throws Exception {
        try (ServerSocket open = new ServerSocket(0)) {
            mvc.perform(json(post("/api/services").session(admin),
                    service("SSH", "http://nas", "tcp://127.0.0.1:" + open.getLocalPort())))
                    .andExpect(status().isCreated());
        }
        mvc.perform(json(post("/api/services").session(admin), service("Broken", "http://nas", "tcp://127.0.0.1:1")))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/services").session(admin))
                .andExpect(jsonPath("$[0].name").value("Broken"))
                .andExpect(jsonPath("$[0].recentChecks[0].online").value(false))
                .andExpect(jsonPath("$[0].uptimePercent").value(0.0))
                .andExpect(jsonPath("$[1].recentChecks[0].online").value(true))
                .andExpect(jsonPath("$[1].uptimePercent").value(100.0));
    }

    @Test
    void unsafeLinksAreRejected() throws Exception {
        mvc.perform(json(post("/api/services").session(admin), service("Bad", "javascript:alert(1)", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("http://")));
        mvc.perform(json(post("/api/services").session(admin), service("Bad", "http://nas", "tcp://nas")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void latencyIsGroupedAndOutagesAreCounted() throws Exception {
        // Both samples fall into one ten-minute bucket.
        jdbc.sql("""
                INSERT INTO internet_sample VALUES
                (date_bin('10 min', now(), '2000-01-01') - interval '10 min', 20),
                (date_bin('10 min', now(), '2000-01-01') - interval '9 min', NULL)
                """).update();
        mvc.perform(get("/api/internet").param("range", "DAY").session(admin))
                .andExpect(jsonPath("$.latency.length()").value(1))
                .andExpect(jsonPath("$.latency[0].latencyMs").value(20.0))
                .andExpect(jsonPath("$.latency[0].failed").value(1))
                .andExpect(jsonPath("$.latency[0].total").value(2))
                .andExpect(jsonPath("$.latest.latencyMs").isEmpty());
    }

    @Test
    void serverStatusHasPlausibleValues() throws Exception {
        mvc.perform(get("/api/server").session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memoryTotalBytes").isNumber())
                .andExpect(jsonPath("$.diskTotalBytes").isNumber());
    }

    @Test
    void agentReportNeedsTheTokenAndIsShown() throws Exception {
        String report = """
                {"ports": [{"container": "web", "port": 8080, "openToNetwork": true}]}
                """;
        mvc.perform(post("/api/agent/report").contentType(MediaType.APPLICATION_JSON).content(report)
                .header("X-Agent-Token", "wrong")).andExpect(status().isForbidden());
        mvc.perform(post("/api/agent/report").contentType(MediaType.APPLICATION_JSON).content(report))
                .andExpect(status().isForbidden());
        // The second report replaces the first.
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/agent/report").contentType(MediaType.APPLICATION_JSON).content(report)
                    .header("X-Agent-Token", "test-token")).andExpect(status().isNoContent());
        }

        mvc.perform(get("/api/ports")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/ports").session(admin))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].container").value("web"))
                .andExpect(jsonPath("$[0].port").value(8080));
    }

    @Test
    void portLogsComeFromTheAgent() throws Exception {
        mvc.perform(get("/api/ports/22/logs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/ports/22/logs").session(admin)).andExpect(status().isBadGateway());

        HttpServer agent = HttpServer.create(new InetSocketAddress("127.0.0.1", 18090), 0);
        agent.createContext("/", exchange -> {
            boolean known = exchange.getRequestURI().getPath().equals("/logs/22")
                    && "test-token".equals(exchange.getRequestHeaders().getFirst("X-Agent-Token"));
            byte[] body = "{\"name\":\"sshd\",\"source\":\"ssh.service\",\"text\":\"Accepted\"}".getBytes();
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(known ? 200 : 404, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        agent.start();
        try {
            mvc.perform(get("/api/ports/22/logs").session(admin))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("sshd"))
                    .andExpect(jsonPath("$.text").value("Accepted"));
            mvc.perform(get("/api/ports/23/logs").session(admin)).andExpect(status().isNotFound());
        } finally {
            agent.stop(0);
        }
    }

    @Test
    void serviceOutageIsLoggedOnceAndEnds() throws Exception {
        String offline = service("NAS", "http://nas", "tcp://127.0.0.1:1");
        mvc.perform(json(post("/api/services").session(admin), offline)).andExpect(status().isCreated());
        long id = jdbc.sql("SELECT id FROM lab_service").query(Long.class).single();
        mvc.perform(json(put("/api/services/" + id).session(admin), offline)).andExpect(status().isNoContent());

        mvc.perform(delete("/api/errors").session(admin).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/errors").session(admin))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].message").value("NAS is offline"))
                .andExpect(jsonPath("$[0].ongoing").value(true));

        try (ServerSocket open = new ServerSocket(0)) {
            mvc.perform(json(put("/api/services/" + id).session(admin),
                    service("NAS", "http://nas", "tcp://127.0.0.1:" + open.getLocalPort()))).andExpect(status().isNoContent());
        }
        mvc.perform(get("/api/errors").session(admin))
                .andExpect(jsonPath("$[0].ongoing").value(false))
                .andExpect(jsonPath("$[0].endedAt").isNotEmpty());
    }

    private MockHttpSession login(String username) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login")
                        .param("username", username).param("password", PASSWORD).with(csrf()))
                .andExpect(status().isNoContent())
                .andReturn().getRequest().getSession();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String credentials(String username) {
        return "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD);
    }

    private static String service(String name, String url, String checkUrl) {
        return "{\"name\":\"%s\",\"url\":\"%s\",\"checkUrl\":\"%s\",\"category\":\"Lab\"}"
                .formatted(name, url, checkUrl);
    }
}
