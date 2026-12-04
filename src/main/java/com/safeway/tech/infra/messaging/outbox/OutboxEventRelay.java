package com.safeway.tech.infra.messaging.outbox;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Slf4j
@Component
public class OutboxEventRelay {

    private final OutboxEventRepository outboxEventRepository;
    private final RabbitTemplate rabbitTemplate;
    private final OutboxProperties properties;
    private final Clock clock;

    @Autowired
    public OutboxEventRelay(
            OutboxEventRepository outboxEventRepository,
            RabbitTemplate rabbitTemplate,
            OutboxProperties properties
    ) {
        this(outboxEventRepository, rabbitTemplate, properties, Clock.systemUTC());
    }

    OutboxEventRelay(
            OutboxEventRepository outboxEventRepository,
            RabbitTemplate rabbitTemplate,
            OutboxProperties properties,
            Clock clock
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public int publishPendingBatch() {
        Instant now = Instant.now(clock);
        List<OutboxEvent> dueEvents = outboxEventRepository.findDueEventsForUpdate(
                OutboxEventStatus.PENDING,
                now,
                PageRequest.of(0, properties.getBatchSize())
        );

        int published = 0;
        for (OutboxEvent event : dueEvents) {
            try {
                Message message = buildMessage(event);
                rabbitTemplate.send(event.getExchangeName(), event.getRoutingKey(), message);
                event.markSent(Instant.now(clock));
                outboxEventRepository.save(event);
                published++;
            } catch (Exception ex) {
                Instant failureTime = Instant.now(clock);
                event.markAttemptFailed(
                        ex.getMessage(),
                        failureTime,
                        properties.getMaxAttempts(),
                        properties.getBaseBackoffSeconds()
                );
                outboxEventRepository.save(event);
                log.warn(
                        "Failed to publish outbox event {} (attempt {}/{}, status={}): {}",
                        event.getId(),
                        event.getAttempts(),
                        properties.getMaxAttempts(),
                        event.getStatus(),
                        ex.getMessage()
                );
                break;
            }
        }
        return published;
    }

    @Transactional
    public int cleanupOldSentEvents() {
        Instant cutoff = Instant.now(clock).minus(properties.getRetentionDays(), ChronoUnit.DAYS);
        int deleted = outboxEventRepository.deleteByStatusAndProcessedAtBefore(OutboxEventStatus.SENT, cutoff);
        if (deleted > 0) {
            log.info("Cleaned up {} sent outbox events older than {}", deleted, cutoff);
        }
        return deleted;
    }

    private Message buildMessage(OutboxEvent event) {
        MessageProperties messageProperties = new MessageProperties();
        messageProperties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        messageProperties.setContentEncoding(StandardCharsets.UTF_8.name());
        messageProperties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        messageProperties.setMessageId(event.getId().toString());
        return new Message(event.getPayload().getBytes(StandardCharsets.UTF_8), messageProperties);
    }
}
