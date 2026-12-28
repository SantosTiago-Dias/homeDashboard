-- Ports published by Docker containers, replaced by every report of the agent.
CREATE TABLE container_port (
    container       VARCHAR(255) NOT NULL,
    port            INTEGER      NOT NULL CHECK (port BETWEEN 1 AND 65535),
    open_to_network BOOLEAN      NOT NULL,
    PRIMARY KEY (container, port)
);
