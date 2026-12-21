package io.github.cassiocintra.workspace_management.domain.invite;

import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder(toBuilder = true)
public class Invite {

    private UUID id;
    private String email;
    private WorkspaceRole role;
    private String token;
    private Instant expiresAt;
    private InviteStatus status;
    private Instant createdAt;
    private String invitedBy;

    public Invite accept() {
        return with(InviteStatus.ACCEPTED, expiresAt);
    }

    public Invite revoke() {
        return with(InviteStatus.REVOKED, expiresAt);
    }

    public Invite renewUntil(Instant newExpiresAt) {
        return with(status, newExpiresAt);
    }

    public Invite invitedAgain(WorkspaceRole newRole, String newInvitedBy) {
        return toBuilder().role(newRole).invitedBy(newInvitedBy).build();
    }

    private Invite with(InviteStatus newStatus, Instant newExpiresAt) {
        return toBuilder().status(newStatus).expiresAt(newExpiresAt).build();
    }

    public InviteStatus statusAt(Instant now) {
        return status == InviteStatus.PENDING && expiresAt.isBefore(now) ? InviteStatus.EXPIRED : status;
    }
}
