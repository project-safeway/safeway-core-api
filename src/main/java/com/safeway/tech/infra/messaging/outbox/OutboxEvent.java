package com.safeway.tech.infra.messaging.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox_events")
@Getter
@Setter
@NoArgsConstructor
public class OutboxEvent {

    private static final int MAX_ERROR_LENGTH = 500;
    private static final long MAX_BACKOFF_SECONDS = 300L;

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36, nullable = false, updatable = false)
    private UUID id;

    @Column(name = "aggregate_type", nullable = false, length = 50)
    private String aggregateType;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "aggregate_id", nullable = false, length = 36)
    private UUID aggregateId;

    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType;

    @Column(name = "exchange_name", nullable = false, length = 100)
    private String exchangeName;

    @Column(name = "routing_key", nullable = false, length = 100)
    private String routingKey;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboxEventStatus status = OutboxEventStatus.PENDING;

    @Column(nullable = false)
    private int attempts = 0;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_error", length = MAX_ERROR_LENGTH)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    public static OutboxEvent pending(
            UUID eventId,
            String aggregateType,
            UUID aggregateId,
            String eventType,
            String exchangeName,
            String routingKey,
            String payload,
            Instant now
    ) {
        OutboxEvent event = new OutboxEvent();
        event.id = eventId;
        event.aggregateType = aggregateType;
        event.aggregateId = aggregateId;
        event.eventType = eventType;
        event.exchangeName = exchangeName;
        event.routingKey = routingKey;
        event.payload = payload;
        event.status = OutboxEventStatus.PENDING;
        event.attempts = 0;
        event.createdAt = now;
        event.nextAttemptAt = now;
        return event;
    }

    public void markSent(Instant now) {
        this.status = OutboxEventStatus.SENT;
        this.processedAt = now;
        this.lastError = null;
    }

    public void markAttemptFailed(String errorMessage, Instant now, int maxAttempts, long baseBackoffSeconds) {
        this.attempts += 1;
        this.lastError = truncateError(errorMessage);
        if (this.attempts >= maxAttempts) {
            this.status = OutboxEventStatus.FAILED;
            this.processedAt = now;
        } else {
            long shift = Math.min(this.attempts - 1, 10);
            long delaySeconds = Math.min(baseBackoffSeconds * (1L << shift), MAX_BACKOFF_SECONDS);
            this.nextAttemptAt = now.plusSeconds(delaySeconds);
        }
    }

    private String truncateError(String errorMessage) {
        if (errorMessage == null) {
            return null;
        }
        return errorMessage.length() <= MAX_ERROR_LENGTH
                ? errorMessage
                : errorMessage.substring(0, MAX_ERROR_LENGTH);
    }
}
