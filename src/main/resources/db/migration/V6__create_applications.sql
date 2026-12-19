CREATE TABLE applications (
    id           UUID         PRIMARY KEY,
    workspace_id UUID         NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    name         VARCHAR(100) NOT NULL,
    client_id    VARCHAR(100) NOT NULL UNIQUE,
    created_by   VARCHAR(255) NOT NULL,
    created_at   TIMESTAMP    NOT NULL,
    revoked_at   TIMESTAMP
);

CREATE UNIQUE INDEX applications_active_name ON applications (workspace_id, LOWER(name)) WHERE revoked_at IS NULL;
