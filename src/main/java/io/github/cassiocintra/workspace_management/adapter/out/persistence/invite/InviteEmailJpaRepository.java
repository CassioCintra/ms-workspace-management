package io.github.cassiocintra.workspace_management.adapter.out.persistence.invite;

import io.github.cassiocintra.workspace_management.adapter.out.persistence.entity.InviteEmailEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface InviteEmailJpaRepository extends JpaRepository<InviteEmailEntity, UUID> {

    @Query(value = """
            SELECT * FROM invite_emails
            WHERE status = 'SENDING' AND next_attempt_at <= :now
            ORDER BY next_attempt_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<InviteEmailEntity> lockDue(@Param("now") Instant now, @Param("limit") int limit);

    List<InviteEmailEntity> findAllByInviteIdIn(Collection<UUID> inviteIds);
}
