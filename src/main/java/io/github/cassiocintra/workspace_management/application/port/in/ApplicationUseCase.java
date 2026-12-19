package io.github.cassiocintra.workspace_management.application.port.in;

import io.github.cassiocintra.workspace_management.domain.application.Application;

import java.util.List;
import java.util.UUID;

public interface ApplicationUseCase {

    record CreateApplicationCommand(UUID workspaceId, String name, String createdBy) {}

    record ApplicationCredentials(Application application, String clientSecret) {}

    ApplicationCredentials create(CreateApplicationCommand command);

    List<Application> listActive(UUID workspaceId);

    ApplicationCredentials renewSecret(UUID workspaceId, UUID applicationId);

    void revoke(UUID workspaceId, UUID applicationId);
}
