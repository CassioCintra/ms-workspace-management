package io.github.cassiocintra.workspace_management.adapter.out.persistence.entity;

import io.github.cassiocintra.workspace_management.domain.application.Application;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "applications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApplicationEntity {

    @Id
    private UUID id;

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(nullable = false)
    private String name;

    @Column(name = "client_id", nullable = false, unique = true)
    private String clientId;

    @Column(name = "created_by", nullable = false)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    public static ApplicationEntity from(Application application) {
        return ApplicationEntity.builder()
                .id(application.getId())
                .workspaceId(application.getWorkspaceId())
                .name(application.getName())
                .clientId(application.getClientId())
                .createdBy(application.getCreatedBy())
                .createdAt(application.getCreatedAt())
                .revokedAt(application.getRevokedAt())
                .build();
    }

    public Application toDomain() {
        return Application.builder()
                .id(id)
                .workspaceId(workspaceId)
                .name(name)
                .clientId(clientId)
                .createdBy(createdBy)
                .createdAt(createdAt)
                .revokedAt(revokedAt)
                .build();
    }
}
