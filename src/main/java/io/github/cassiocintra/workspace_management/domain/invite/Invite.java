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

    public Invite withRole(WorkspaceRole newRole) {
        return Invite.builder()
                .id(id).email(email).role(newRole).token(token)
                .expiresAt(expiresAt).status(status)
                .createdAt(createdAt).build();
    }

    private Invite with(InviteStatus newStatus, Instant newExpiresAt) {
        return Invite.builder()
                .id(id).email(email).role(role).token(token)
                .expiresAt(newExpiresAt).status(newStatus)
                .createdAt(createdAt).build();
    }

    /** Status at the given moment: a pending invite past its expiration is expired. */
    public InviteStatus statusAt(Instant now) {
        return status == InviteStatus.PENDING && expiresAt.isBefore(now) ? InviteStatus.EXPIRED : status;
    }
}
