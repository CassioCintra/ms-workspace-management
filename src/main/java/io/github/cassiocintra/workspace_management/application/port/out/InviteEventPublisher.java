package io.github.cassiocintra.workspace_management.application.port.out;

import io.github.cassiocintra.workspace_management.domain.invite.Invite;

import java.time.Instant;
import java.util.UUID;

public interface InviteEventPublisher {

    void publish(Invite invite, UUID workspaceId, String invitedBy);

    void publishRevoked(Invite invite, UUID workspaceId, String revokedBy, Instant revokedAt);
}
