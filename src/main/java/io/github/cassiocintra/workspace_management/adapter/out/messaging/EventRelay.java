package io.github.cassiocintra.workspace_management.adapter.out.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class EventRelay {

    private static final long SEND_TIMEOUT_SECONDS = 10;

    private final EventOutboxRepository outbox;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Scheduled(fixedDelayString = "${users.kafka.relay-interval}")
    @Transactional
    public void relay() {
        for (var pending : outbox.findTop100ByOrderByIdAsc()) {
            try {
                kafkaTemplate.send(pending.getTopic(), pending.getMessageKey(), pending.getPayload())
                        .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (Exception ex) {
                log.warn("Event relay stopped, will retry [outboxId={}, topic={}, error={}]",
                        pending.getId(), pending.getTopic(), ex.getMessage());
                return;
            }
            outbox.delete(pending);
            log.info("Event published [topic={}, key={}, outboxId={}]",
                    pending.getTopic(), pending.getMessageKey(), pending.getId());
        }
    }
}
