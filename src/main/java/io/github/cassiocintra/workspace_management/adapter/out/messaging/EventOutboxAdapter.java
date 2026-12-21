package io.github.cassiocintra.workspace_management.adapter.out.messaging;

import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.adapter.in.web.filter.CorrelatorFilter;
import io.github.cassiocintra.workspace_management.application.port.out.EventPublisher;
import io.github.cassiocintra.workspace_management.domain.event.InviteAction;
import io.github.cassiocintra.workspace_management.domain.event.WorkspaceAction;
import io.github.cassiocintra.workspace_management.domain.invite.Invite;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
public class EventOutboxAdapter implements EventPublisher {

    private final EventOutboxRepository outbox;
    private final JsonMapper jsonMapper;
    private final String inviteTopic;
    private final String workspaceTopic;

    public EventOutboxAdapter(EventOutboxRepository outbox, JsonMapper jsonMapper,
                              @Value("${users.kafka.topics.user-invited}") String inviteTopic,
                              @Value("${users.kafka.topics.workspace-events}") String workspaceTopic) {
        this.outbox = outbox;
        this.jsonMapper = jsonMapper;
        this.inviteTopic = inviteTopic;
        this.workspaceTopic = workspaceTopic;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(InviteAction action, Invite invite, UUID workspaceId, String actorId) {
        var event = new InviteEvent(UUID.randomUUID(), Instant.now(), MDC.get(CorrelatorFilter.MDC_KEY),
                workspaceId, action, actorId, TenantContext.getUserName(), invite.getEmail(), invite.getRole());
        store(inviteTopic, workspaceId, event);
        log.debug("Event stored in outbox [eventId={}, topic={}, action={}, workspaceId={}, actorId={}]",
                event.eventId(), inviteTopic, action, workspaceId, actorId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(WorkspaceAction action, UUID workspaceId, String actorId, String resourceId, Map<String, Object> details) {
        var event = new WorkspaceEvent(UUID.randomUUID(), Instant.now(), MDC.get(CorrelatorFilter.MDC_KEY),
                workspaceId, action, actorId, TenantContext.getUserName(), resourceId, details);
        store(workspaceTopic, workspaceId, event);
        log.debug("Event stored in outbox [eventId={}, topic={}, action={}, workspaceId={}, resourceId={}, actorId={}]",
                event.eventId(), workspaceTopic, action, workspaceId, resourceId, actorId);
    }

    private void store(String topic, UUID workspaceId, Object event) {
        outbox.save(new EventOutboxEntity(topic, workspaceId.toString(), jsonMapper.writeValueAsString(event)));
    }
}
