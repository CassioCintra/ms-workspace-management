package io.github.cassiocintra.workspace_management.adapter.in.web.response;

import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;

import java.util.UUID;

public record UserRoleResponse(UUID workspaceId, WorkspaceRole role) {}
