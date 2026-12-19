package io.github.cassiocintra.workspace_management.domain.invite;

import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class Invite {

    private UUID id;
    private String email;
    private WorkspaceRole role;
    private String token;
    private Instant expiresAt;
    private InviteStatus status;
    private Instant createdAt;

    public Invite accept() {
        return with(InviteStatus.ACCEPTED, expiresAt);
    }

    public Invite revoke() {
        return with(InviteStatus.REVOKED, expiresAt);
    }

    public Invite renewUntil(Instant newExpiresAt) {
        return with(status, newExpiresAt);
    }

    private Invite with(InviteStatus newStatus, Instant newExpiresAt) {
        return Invite.builder()
                .id(id).email(email).role(role).token(token)
                .expiresAt(newExpiresAt).status(newStatus)
                .createdAt(createdAt).build();
    }
}
