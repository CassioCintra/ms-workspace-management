package io.github.cassiocintra.workspace_management.adapter.in.web.response;

import io.github.cassiocintra.workspace_management.application.port.in.InviteUseCase.PendingInvite;
import io.github.cassiocintra.workspace_management.domain.invite.InviteEmailFailure;
import io.github.cassiocintra.workspace_management.domain.invite.InviteEmailStatus;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;

import java.time.Instant;
import java.util.UUID;

public record InviteResponse(
        UUID id,
        String email,
        WorkspaceRole role,
        InviteStatus status,
        Instant expiresAt,
        Instant createdAt,
        String invitedBy,
        InviteEmailStatus emailStatus,
        InviteEmailFailure emailFailure
) {
    public static InviteResponse from(PendingInvite pending) {
        var invite = pending.invite();
        return new InviteResponse(
                invite.getId(),
                invite.getEmail(),
                invite.getRole(),
                invite.statusAt(Instant.now()),
                invite.getExpiresAt(),
                invite.getCreatedAt(),
                invite.getInvitedBy(),
                pending.email().getStatus(),
                pending.email().getFailure()
        );
    }
}
