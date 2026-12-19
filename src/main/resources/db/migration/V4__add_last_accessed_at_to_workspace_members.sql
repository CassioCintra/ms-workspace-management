ALTER TABLE workspace_members ADD COLUMN last_accessed_at TIMESTAMP;

CREATE INDEX idx_workspace_members_user_last_accessed
    ON workspace_members (user_id, last_accessed_at DESC NULLS LAST);
