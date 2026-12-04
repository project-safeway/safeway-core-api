package com.safeway.tech.infra.messaging.outbox;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OutboxEventScheduler {

    private final OutboxEventRelay outboxEventRelay;

    @Scheduled(fixedDelayString = "${safeway.outbox.poll-interval-ms:3000}")
    public void dispatchPendingEvents() {
        outboxEventRelay.publishPendingBatch();
    }

    @Scheduled(cron = "${safeway.outbox.cleanup-cron:0 0 3 * * *}")
    public void cleanupSentEvents() {
        outboxEventRelay.cleanupOldSentEvents();
    }
}
