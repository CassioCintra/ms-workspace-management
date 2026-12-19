package io.github.cassiocintra.workspace_management.application.port.out;

import io.github.cassiocintra.workspace_management.domain.application.Application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApplicationRepository {

    Application save(Application application);

    Optional<Application> findActive(UUID workspaceId, UUID id);

    List<Application> findAllActive(UUID workspaceId);
}
