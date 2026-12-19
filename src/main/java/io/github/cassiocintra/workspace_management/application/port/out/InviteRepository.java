package io.github.cassiocintra.workspace_management.application.port.out;

import java.util.UUID;
import java.util.List;
import io.github.cassiocintra.workspace_management.domain.invite.Invite;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;

import java.util.Optional;

public interface InviteRepository {

    Invite save(Invite invite);

    Optional<Invite> findByToken(String token);

    Optional<Invite> findByEmailAndStatus(String email, InviteStatus status);

    Optional<Invite> findById(UUID id);

    List<Invite> findAllByStatus(InviteStatus status);
}
