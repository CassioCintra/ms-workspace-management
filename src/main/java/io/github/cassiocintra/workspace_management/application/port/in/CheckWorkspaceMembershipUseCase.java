package io.github.cassiocintra.workspace_management.application.port.in;

import java.util.Optional;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import java.util.UUID;

public interface CheckWorkspaceMembershipUseCase {

    /** Role of the user in the workspace, or empty when the user is not a member. */
    Optional<WorkspaceRole> findRole(UUID workspaceId, String userId);
}
