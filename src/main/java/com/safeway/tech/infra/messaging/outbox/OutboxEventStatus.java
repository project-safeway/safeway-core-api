package com.safeway.tech.infra.messaging.outbox;

public enum OutboxEventStatus {
    PENDING,
    SENT,
    FAILED
}
