package io.github.cassiocintra.workspace_management.adapter.out.messaging;

import io.github.cassiocintra.workspace_management.domain.invite.Invite;

import java.time.Instant;
import java.util.UUID;

public record InviteRevokedEvent(
        String action,
        String workspaceId,
        String inviteeEmail,
        String role,
        String revokedBy,
        Instant revokedAt
) implements InviteEvent {
    public static InviteRevokedEvent from(Invite invite, UUID workspaceId, String revokedBy, Instant revokedAt) {
        return new InviteRevokedEvent(
                "REVOKED",
                workspaceId.toString(),
                invite.getEmail(),
                invite.getRole().name(),
                revokedBy,
                revokedAt
        );
    }
}
