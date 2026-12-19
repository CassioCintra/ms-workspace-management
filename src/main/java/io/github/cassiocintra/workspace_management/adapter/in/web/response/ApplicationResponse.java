package io.github.cassiocintra.workspace_management.adapter.in.web.response;

import io.github.cassiocintra.workspace_management.domain.application.Application;

import java.time.Instant;
import java.util.UUID;

public record ApplicationResponse(UUID id, String name, String clientId, String createdBy, Instant createdAt) {

    public static ApplicationResponse from(Application application) {
        return new ApplicationResponse(application.getId(), application.getName(), application.getClientId(),
                application.getCreatedBy(), application.getCreatedAt());
    }
}
