package io.github.cassiocintra.workspace_management.domain.workspace;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder
public class WorkspaceMembership {

    private Workspace workspace;
    private WorkspaceRole role;
    private Instant lastAccessedAt;
}
