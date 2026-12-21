package io.github.cassiocintra.workspace_management.application.port.in;

import java.util.UUID;

public interface AcceptInviteUseCase {

    record AcceptInviteCommand(String token) {}

    UUID acceptInvite(AcceptInviteCommand command);
}
