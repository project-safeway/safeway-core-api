package com.safeway.tech.infra.messaging.outbox;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.PageRequest;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxEventRelayTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private RabbitTemplate rabbitTemplate;

    private OutboxProperties properties;
    private Instant now;
    private OutboxEventRelay relay;

    @BeforeEach
    void setUp() {
        properties = new OutboxProperties();
        properties.setBatchSize(20);
        properties.setMaxAttempts(3);
        properties.setBaseBackoffSeconds(5L);
        properties.setRetentionDays(7);
        now = Instant.parse("2026-10-22T21:15:00Z");
        Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);
        relay = new OutboxEventRelay(outboxEventRepository, rabbitTemplate, properties, fixedClock);
    }

    @Test
    void publishesPendingEventAsPersistentJsonAndMarksSent() {
        UUID eventId = UUID.randomUUID();
        String payload = "{\"id\":\"" + eventId + "\",\"tipo\":\"ALUNO_CRIADO\"}";
        OutboxEvent event = OutboxEvent.pending(
                eventId, "STUDENT", UUID.randomUUID(), "ALUNO_CRIADO",
                "aluno.exchange", "aluno.criado", payload, now.minusSeconds(10)
        );
        when(outboxEventRepository.findDueEventsForUpdate(
                OutboxEventStatus.PENDING, now, PageRequest.of(0, 20)))
                .thenReturn(List.of(event));

        int published = relay.publishPendingBatch();

        assertThat(published).isEqualTo(1);
        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.SENT);
        assertThat(event.getProcessedAt()).isEqualTo(now);
        assertThat(event.getLastError()).isNull();

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(eq("aluno.exchange"), eq("aluno.criado"), messageCaptor.capture());

        Message sent = messageCaptor.getValue();
        assertThat(new String(sent.getBody(), StandardCharsets.UTF_8)).isEqualTo(payload);
        assertThat(sent.getMessageProperties().getContentType()).isEqualTo(MessageProperties.CONTENT_TYPE_JSON);
        assertThat(sent.getMessageProperties().getContentEncoding()).isEqualTo(StandardCharsets.UTF_8.name());
        assertThat(sent.getMessageProperties().getDeliveryMode()).isEqualTo(MessageDeliveryMode.PERSISTENT);
        assertThat(sent.getMessageProperties().getMessageId()).isEqualTo(eventId.toString());
        verify(outboxEventRepository).save(event);
    }

    @Test
    void schedulesBackoffAndStopsBatchWhenBrokerUnavailable() {
        OutboxEvent first = OutboxEvent.pending(
                UUID.randomUUID(), "STUDENT", UUID.randomUUID(), "ALUNO_CRIADO",
                "aluno.exchange", "aluno.criado", "{}", now.minusSeconds(10)
        );
        OutboxEvent second = OutboxEvent.pending(
                UUID.randomUUID(), "STUDENT", UUID.randomUUID(), "ALUNO_ATUALIZADO",
                "aluno.exchange", "aluno.atualizado", "{}", now.minusSeconds(5)
        );
        when(outboxEventRepository.findDueEventsForUpdate(
                OutboxEventStatus.PENDING, now, PageRequest.of(0, 20)))
                .thenReturn(List.of(first, second));
        doThrow(new AmqpConnectException(new RuntimeException("Connection refused")))
                .when(rabbitTemplate).send(eq("aluno.exchange"), eq("aluno.criado"), any(Message.class));

        int published = relay.publishPendingBatch();

        assertThat(published).isZero();
        assertThat(first.getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(first.getAttempts()).isEqualTo(1);
        assertThat(first.getNextAttemptAt()).isEqualTo(now.plusSeconds(5));
        assertThat(first.getLastError()).contains("Connection refused");
        assertThat(second.getAttempts()).isZero();
        verify(rabbitTemplate, times(1)).send(any(), any(), any(Message.class));
        verify(outboxEventRepository, times(1)).save(first);
    }

    @Test
    void marksEventAsFailedAfterReachingMaxAttempts() {
        OutboxEvent event = OutboxEvent.pending(
                UUID.randomUUID(), "STUDENT", UUID.randomUUID(), "ALUNO_CRIADO",
                "aluno.exchange", "aluno.criado", "{}", now.minusSeconds(60)
        );
        event.setAttempts(2);
        when(outboxEventRepository.findDueEventsForUpdate(
                OutboxEventStatus.PENDING, now, PageRequest.of(0, 20)))
                .thenReturn(List.of(event));
        doThrow(new RuntimeException("Broker error"))
                .when(rabbitTemplate).send(any(), any(), any(Message.class));

        relay.publishPendingBatch();

        assertThat(event.getAttempts()).isEqualTo(3);
        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.FAILED);
        assertThat(event.getProcessedAt()).isEqualTo(now);
        assertThat(event.getLastError()).isEqualTo("Broker error");
    }

    @Test
    void cleansUpOldSentEventsBeforeRetentionCutoff() {
        Instant expectedCutoff = Instant.parse("2026-10-15T21:15:00Z");
        when(outboxEventRepository.deleteByStatusAndProcessedAtBefore(OutboxEventStatus.SENT, expectedCutoff))
                .thenReturn(4);

        int deleted = relay.cleanupOldSentEvents();

        assertThat(deleted).isEqualTo(4);
        verify(outboxEventRepository).deleteByStatusAndProcessedAtBefore(OutboxEventStatus.SENT, expectedCutoff);
    }
}
