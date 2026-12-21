package io.github.cassiocintra.workspace_management.adapter.out.messaging;

import io.github.cassiocintra.workspace_management.domain.event.InviteAction;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;

import java.time.Instant;
import java.util.UUID;

record InviteEvent(
        UUID eventId,
        Instant occurredAt,
        String correlator,
        UUID workspaceId,
        InviteAction action,
        String actorId,
        String actorName,
        String inviteeEmail,
        WorkspaceRole role
) {}
