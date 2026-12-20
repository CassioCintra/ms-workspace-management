package io.github.cassiocintra.workspace_management.domain.event;

public enum WorkspaceAction {
    WORKSPACE_CREATED,
    MEMBER_ROLE_CHANGED,
    MEMBER_REMOVED,
    APPLICATION_CREATED,
    APPLICATION_REVOKED,
    APPLICATION_SECRET_RENEWED
}
