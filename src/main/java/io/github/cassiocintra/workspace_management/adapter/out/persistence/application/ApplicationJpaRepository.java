package io.github.cassiocintra.workspace_management.adapter.out.persistence.application;

import io.github.cassiocintra.workspace_management.adapter.out.persistence.entity.ApplicationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApplicationJpaRepository extends JpaRepository<ApplicationEntity, UUID> {

    Optional<ApplicationEntity> findByWorkspaceIdAndIdAndRevokedAtIsNull(UUID workspaceId, UUID id);

    List<ApplicationEntity> findAllByWorkspaceIdAndRevokedAtIsNullOrderByCreatedAtDesc(UUID workspaceId);
}
