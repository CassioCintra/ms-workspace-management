package io.github.cassiocintra.workspace_management.domain.application;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder(toBuilder = true)
public class Application {

    private static final String CLIENT_ID_PREFIX = "app-";

    private UUID id;
    private UUID workspaceId;
    private String name;
    private String clientId;
    private String createdBy;
    private Instant createdAt;
    private Instant revokedAt;

    public static Application create(UUID workspaceId, String name, String createdBy, Instant now) {
        UUID id = UUID.randomUUID();
        return Application.builder()
                .id(id)
                .workspaceId(workspaceId)
                .name(name)
                .clientId(CLIENT_ID_PREFIX + id)
                .createdBy(createdBy)
                .createdAt(now)
                .build();
    }

    public Application revoke(Instant now) {
        return toBuilder().revokedAt(now).build();
    }
}
