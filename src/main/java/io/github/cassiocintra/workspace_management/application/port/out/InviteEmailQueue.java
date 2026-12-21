package io.github.cassiocintra.workspace_management.application.port.out;

import io.github.cassiocintra.workspace_management.domain.invite.InviteEmail;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface InviteEmailQueue {

    void save(InviteEmail email);

    List<InviteEmail> lockDue(Instant now, int limit);

    List<InviteEmail> findByInviteIds(Collection<UUID> inviteIds);

    void delete(UUID inviteId);
}
