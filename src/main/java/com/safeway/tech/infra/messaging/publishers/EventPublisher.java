package com.safeway.tech.infra.messaging.publishers;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.safeway.tech.domain.models.Student;
import com.safeway.tech.infra.messaging.config.RabbitMQProperties;
import com.safeway.tech.infra.messaging.event.StudentEvent;
import com.safeway.tech.infra.messaging.outbox.OutboxEvent;
import com.safeway.tech.infra.messaging.outbox.OutboxEventRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

@Slf4j
@Component
public class EventPublisher {

    private static final String STUDENT_AGGREGATE = "STUDENT";

    private final OutboxEventRepository outboxEventRepository;
    private final RabbitMQProperties rabbitMQProperties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Autowired
    public EventPublisher(
            OutboxEventRepository outboxEventRepository,
            RabbitMQProperties rabbitMQProperties,
            ObjectMapper objectMapper
    ) {
        this(outboxEventRepository, rabbitMQProperties, objectMapper, Clock.systemUTC());
    }

    EventPublisher(
            OutboxEventRepository outboxEventRepository,
            RabbitMQProperties rabbitMQProperties,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.rabbitMQProperties = rabbitMQProperties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public void publishStudentCreated(Student student, UUID userId) {
        enqueue(student, userId, "ALUNO_CRIADO", rabbitMQProperties.getRoutingKeys().getAlunoCriado());
    }

    public void publishStudentUpdated(Student student, UUID userId) {
        enqueue(student, userId, "ALUNO_ATUALIZADO", rabbitMQProperties.getRoutingKeys().getAlunoAtualizado());
    }

    public void publishStudentDeactivated(Student student, UUID userId) {
        enqueue(student, userId, "ALUNO_INATIVADO", rabbitMQProperties.getRoutingKeys().getAlunoInativado());
    }

    private void enqueue(Student student, UUID userId, String eventType, String routingKey) {
        String exchange = rabbitMQProperties.getExchanges().getAluno();
        if (exchange == null || exchange.isBlank() || routingKey == null || routingKey.isBlank()) {
            throw new IllegalStateException("Student event exchange and routing key must be configured");
        }

        UUID eventId = UUID.randomUUID();
        StudentEvent event = new StudentEvent(
                eventId,
                student.getId(),
                userId,
                student.getName(),
                student.getMonthlyFee(),
                student.getDueDate(),
                student.isActive(),
                eventType,
                LocalDateTime.now(clock)
        );

        String payload = serialize(event);
        OutboxEvent outboxEvent = OutboxEvent.pending(
                eventId,
                STUDENT_AGGREGATE,
                student.getId(),
                eventType,
                exchange,
                routingKey,
                payload,
                Instant.now(clock)
        );
        outboxEventRepository.save(outboxEvent);
        log.info("Enqueued outbox event {} ({}) for student {}", eventId, eventType, student.getId());
    }

    private String serialize(StudentEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize student event for outbox", ex);
        }
    }
}
