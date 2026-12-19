package io.github.cassiocintra.workspace_management.adapter.in.web.response;

import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceMembership;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;

import java.time.Instant;
import java.util.UUID;

public record UserWorkspaceResponse(
        UUID id,
        String name,
        String slug,
        WorkspaceRole role,
        Instant lastAccessedAt
) {
    public static UserWorkspaceResponse from(WorkspaceMembership membership) {
        return new UserWorkspaceResponse(
                membership.getWorkspace().getId(),
                membership.getWorkspace().getName(),
                membership.getWorkspace().getSlug(),
                membership.getRole(),
                membership.getLastAccessedAt()
        );
    }
}
