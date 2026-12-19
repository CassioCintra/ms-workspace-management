package io.github.cassiocintra.workspace_management.application.port.out;

import java.util.UUID;

public interface FlagReadAccess {

    void grant(UUID workspaceId);
}
