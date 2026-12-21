package io.github.cassiocintra.workspace_management.adapter.out.persistence.invite;

import io.github.cassiocintra.workspace_management.adapter.out.persistence.entity.InviteEmailEntity;
import io.github.cassiocintra.workspace_management.application.port.out.InviteEmailQueue;
import io.github.cassiocintra.workspace_management.domain.invite.InviteEmail;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Component
public class InviteEmailPersistenceAdapter implements InviteEmailQueue {

    private final InviteEmailJpaRepository jpaRepository;

    public InviteEmailPersistenceAdapter(InviteEmailJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public void save(InviteEmail email) {
        jpaRepository.save(InviteEmailEntity.from(email));
    }

    @Override
    public List<InviteEmail> lockDue(Instant now, int limit) {
        return jpaRepository.lockDue(now, limit).stream().map(InviteEmailEntity::toDomain).toList();
    }

    @Override
    public List<InviteEmail> findByInviteIds(Collection<UUID> inviteIds) {
        return jpaRepository.findAllByInviteIdIn(inviteIds).stream().map(InviteEmailEntity::toDomain).toList();
    }

    @Override
    public void delete(UUID inviteId) {
        jpaRepository.deleteById(inviteId);
    }
}
