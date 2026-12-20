package io.github.cassiocintra.workspace_management.adapter.out.messaging;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.List;

interface EventOutboxRepository extends JpaRepository<EventOutboxEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<EventOutboxEntity> findTop100ByOrderByIdAsc();
}
