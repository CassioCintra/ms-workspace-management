package io.github.cassiocintra.workspace_management.adapter.out.messaging;

import io.github.cassiocintra.workspace_management.domain.event.WorkspaceAction;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

record WorkspaceEvent(
        UUID eventId,
        Instant occurredAt,
        String correlator,
        UUID workspaceId,
        WorkspaceAction action,
        String actorId,
        String actorName,
        String resourceId,
        Map<String, Object> details
) {}
