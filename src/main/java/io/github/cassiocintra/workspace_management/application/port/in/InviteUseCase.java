package io.github.cassiocintra.workspace_management.application.port.in;

import java.util.List;
import io.github.cassiocintra.workspace_management.domain.invite.Invite;
import io.github.cassiocintra.workspace_management.domain.invite.InviteEmail;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;

import java.time.Instant;
import java.util.UUID;

public interface InviteUseCase {

    record CreateInviteCommand(UUID workspaceId, String email, WorkspaceRole role) {}

    record InviteInfo(String email, String workspaceName, WorkspaceRole role, Instant expiresAt, InviteStatus status,
                      String invitedBy) {}

    record PendingInvite(Invite invite, InviteEmail email) {}

    PendingInvite createInvite(CreateInviteCommand command);

    InviteInfo getInviteInfo(String token);

    List<PendingInvite> listPendingInvites(UUID workspaceId);

    PendingInvite resendInvite(UUID workspaceId, UUID inviteId);

    void revokeInvite(UUID workspaceId, UUID inviteId);
}
