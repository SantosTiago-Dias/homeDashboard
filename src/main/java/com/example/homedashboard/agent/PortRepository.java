package com.example.homedashboard.agent;

import com.example.homedashboard.agent.AgentReport.Port;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** The ports from the latest report. They are stored because the agent only runs once a day. */
@Repository
class PortRepository {

    private final JdbcClient jdbc;

    PortRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void replaceAll(List<Port> ports) {
        jdbc.sql("DELETE FROM container_port").update();
        for (Port port : ports) {
            jdbc.sql("""
                            INSERT INTO container_port (container, port, open_to_network)
                            VALUES (:container, :port, :open) ON CONFLICT DO NOTHING
                            """)
                    .param("container", port.container())
                    .param("port", port.port())
                    .param("open", port.openToNetwork())
                    .update();
        }
    }

    List<Port> findAll() {
        return jdbc.sql("SELECT * FROM container_port ORDER BY container, port")
                .query((rs, row) -> new Port(
                        rs.getString("container"), rs.getInt("port"), rs.getBoolean("open_to_network")))
                .list();
    }
}
