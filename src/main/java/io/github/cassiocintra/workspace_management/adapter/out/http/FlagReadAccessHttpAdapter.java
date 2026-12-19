package io.github.cassiocintra.workspace_management.adapter.out.http;

import io.github.cassiocintra.workspace_management.application.port.out.FlagReadAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class FlagReadAccessHttpAdapter implements FlagReadAccess {

    private final RestClient serviceRestClient;
    private final ServicesProperties properties;

    @Override
    public void grant(UUID workspaceId) {
        ServiceCall.to("ms-feature-flags-management", () -> serviceRestClient.put()
                .uri(properties.featureFlagsUrl() + "/internal/workspaces/{id}/read-access", workspaceId)
                .retrieve()
                .toBodilessEntity());
    }
}
