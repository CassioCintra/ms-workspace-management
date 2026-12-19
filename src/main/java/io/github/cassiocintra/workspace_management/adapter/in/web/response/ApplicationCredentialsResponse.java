package io.github.cassiocintra.workspace_management.adapter.in.web.response;

import io.github.cassiocintra.workspace_management.application.port.in.ApplicationUseCase.ApplicationCredentials;

import java.util.UUID;

public record ApplicationCredentialsResponse(UUID id, String name, String clientId, String clientSecret) {

    public static ApplicationCredentialsResponse from(ApplicationCredentials credentials) {
        return new ApplicationCredentialsResponse(credentials.application().getId(), credentials.application().getName(),
                credentials.application().getClientId(), credentials.clientSecret());
    }
}
