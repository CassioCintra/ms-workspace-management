package io.github.cassiocintra.workspace_management.adapter.out.http;

import io.github.cassiocintra.workspace_management.domain.exception.ServiceUnavailableException;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.web.client.RestClientException;

import java.util.function.Supplier;

final class ServiceCall {

    private ServiceCall() {}

    static <T> T to(String service, Supplier<T> call) {
        try {
            return call.get();
        } catch (RestClientException | OAuth2AuthorizationException ex) {
            throw ServiceUnavailableException.unavailable(service, ex);
        }
    }
}
