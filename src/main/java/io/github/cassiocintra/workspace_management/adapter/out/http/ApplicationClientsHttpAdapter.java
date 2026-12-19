package io.github.cassiocintra.workspace_management.adapter.out.http;

import io.github.cassiocintra.workspace_management.application.port.out.ApplicationClients;
import io.github.cassiocintra.workspace_management.domain.application.Application;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

@Component
@RequiredArgsConstructor
public class ApplicationClientsHttpAdapter implements ApplicationClients {

    private static final String SERVICE = "ms-auth";

    private final RestClient serviceRestClient;
    private final ServicesProperties properties;

    @Override
    public String create(Application application) {
        return secretFrom(() -> serviceRestClient.post()
                .uri(properties.msAuthUrl() + "/internal/applications")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new CreateClient(application.getClientId(), application.getWorkspaceId()))
                .retrieve()
                .body(ClientSecret.class));
    }

    @Override
    public String renewSecret(Application application) {
        return secretFrom(() -> serviceRestClient.post()
                .uri(properties.msAuthUrl() + "/internal/applications/{clientId}/secret", application.getClientId())
                .retrieve()
                .body(ClientSecret.class));
    }

    @Override
    public void revoke(Application application) {
        ServiceCall.to(SERVICE, () -> serviceRestClient.delete()
                .uri(properties.msAuthUrl() + "/internal/applications/{clientId}", application.getClientId())
                .retrieve()
                .onStatus(status -> status.isSameCodeAs(HttpStatus.NOT_FOUND), (request, response) -> {})
                .toBodilessEntity());
    }

    private static String secretFrom(Supplier<ClientSecret> call) {
        return ServiceCall.to(SERVICE, () -> Optional.ofNullable(call.get())
                .map(ClientSecret::clientSecret)
                .orElseThrow(() -> new RestClientException("No secret in the response")));
    }

    private record CreateClient(String clientId, UUID workspaceId) {}

    private record ClientSecret(String clientSecret) {}
}
