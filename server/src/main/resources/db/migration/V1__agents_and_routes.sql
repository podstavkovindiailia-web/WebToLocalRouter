CREATE TABLE agent (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name         TEXT        NOT NULL UNIQUE,
    -- SHA-256 of the token. The token itself is random, so it needs no salt or slow hash.
    token_hash   BYTEA       NOT NULL UNIQUE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_seen_at TIMESTAMPTZ
);

CREATE TABLE route (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    subdomain   TEXT    NOT NULL UNIQUE,
    agent_id    BIGINT  NOT NULL REFERENCES agent (id) ON DELETE CASCADE,
    target_host TEXT    NOT NULL,
    target_port INTEGER NOT NULL CHECK (target_port BETWEEN 1 AND 65535),
    enabled     BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX route_agent_id_idx ON route (agent_id);
