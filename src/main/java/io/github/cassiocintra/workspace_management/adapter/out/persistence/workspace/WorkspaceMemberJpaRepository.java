package io.github.cassiocintra.workspace_management.adapter.out.persistence.workspace;

import io.github.cassiocintra.workspace_management.adapter.out.persistence.entity.WorkspaceEntity;
import java.time.Instant;
import io.github.cassiocintra.workspace_management.adapter.out.persistence.entity.WorkspaceMemberEntity;
import io.github.cassiocintra.workspace_management.adapter.out.persistence.entity.WorkspaceMemberId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkspaceMemberJpaRepository extends JpaRepository<WorkspaceMemberEntity, WorkspaceMemberId> {

    List<WorkspaceMemberEntity> findAllByIdWorkspaceId(UUID workspaceId);

    Optional<WorkspaceMemberEntity> findByIdWorkspaceIdAndIdUserId(UUID workspaceId, String userId);

    boolean existsByIdWorkspaceIdAndIdUserId(UUID workspaceId, String userId);

    @Transactional
    @Modifying
    @Query("DELETE FROM WorkspaceMemberEntity m WHERE m.id.workspaceId = :workspaceId AND m.id.userId = :userId")
    void deleteByWorkspaceIdAndUserId(UUID workspaceId, String userId);

    @Query("""
            SELECT m AS membership, w AS workspace
            FROM WorkspaceMemberEntity m JOIN WorkspaceEntity w ON w.id = m.id.workspaceId
            WHERE m.id.userId = :userId
            ORDER BY m.lastAccessedAt DESC NULLS LAST, w.name
            """)
    List<MembershipRow> findMembershipsByUserId(String userId);

    @Transactional
    @Modifying
    @Query("""
            UPDATE WorkspaceMemberEntity m SET m.lastAccessedAt = :accessedAt
            WHERE m.id.workspaceId = :workspaceId AND m.id.userId = :userId
            """)
    void updateLastAccessedAt(UUID workspaceId, String userId, Instant accessedAt);

    interface MembershipRow {

        WorkspaceMemberEntity getMembership();

        WorkspaceEntity getWorkspace();
    }
}
