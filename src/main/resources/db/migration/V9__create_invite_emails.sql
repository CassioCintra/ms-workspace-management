CREATE TABLE invite_emails (
    invite_id       UUID         PRIMARY KEY REFERENCES invites(id) ON DELETE CASCADE,
    workspace_id    UUID         NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    inviter_name    VARCHAR(255),
    status          VARCHAR(20)  NOT NULL,
    failure         VARCHAR(20),
    attempts        INT          NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE INDEX invite_emails_due ON invite_emails (next_attempt_at) WHERE status = 'SENDING';
