package io.github.cassiocintra.workspace_management.application.port.out;

import io.github.cassiocintra.workspace_management.domain.event.InviteAction;
import io.github.cassiocintra.workspace_management.domain.event.WorkspaceAction;
import io.github.cassiocintra.workspace_management.domain.invite.Invite;

import java.util.Map;
import java.util.UUID;

public interface EventPublisher {

    void publish(InviteAction action, Invite invite, UUID workspaceId, String actorId);

    void publish(WorkspaceAction action, UUID workspaceId, String actorId, String resourceId, Map<String, Object> details);
}
