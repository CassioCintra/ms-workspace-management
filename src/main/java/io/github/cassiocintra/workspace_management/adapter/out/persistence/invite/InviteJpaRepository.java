package io.github.cassiocintra.workspace_management.adapter.out.persistence.invite;

import java.util.List;
import io.github.cassiocintra.workspace_management.adapter.out.persistence.entity.InviteEntity;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface InviteJpaRepository extends JpaRepository<InviteEntity, UUID> {

    Optional<InviteEntity> findByToken(String token);

    Optional<InviteEntity> findFirstByWorkspaceIdAndEmailAndStatusOrderByCreatedAtDesc(UUID workspaceId, String email, InviteStatus status);

    Optional<InviteEntity> findByWorkspaceIdAndId(UUID workspaceId, UUID id);

    List<InviteEntity> findAllByWorkspaceIdAndStatusOrderByCreatedAtDesc(UUID workspaceId, InviteStatus status);
}
