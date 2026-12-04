package com.safeway.tech.infra.messaging.publishers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.safeway.tech.domain.models.Student;
import com.safeway.tech.infra.messaging.config.RabbitMQProperties;
import com.safeway.tech.infra.messaging.outbox.OutboxEvent;
import com.safeway.tech.infra.messaging.outbox.OutboxEventRepository;
import com.safeway.tech.infra.messaging.outbox.OutboxEventStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class EventPublisherTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    private ObjectMapper objectMapper;
    private RabbitMQProperties rabbitMQProperties;
    private Clock fixedClock;
    private EventPublisher eventPublisher;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().findAndRegisterModules();
        rabbitMQProperties = new RabbitMQProperties();
        rabbitMQProperties.getExchanges().setAluno("aluno.exchange");
        rabbitMQProperties.getRoutingKeys().setAlunoCriado("aluno.criado");
        rabbitMQProperties.getRoutingKeys().setAlunoAtualizado("aluno.atualizado");
        rabbitMQProperties.getRoutingKeys().setAlunoInativado("aluno.inativado");
        fixedClock = Clock.fixed(Instant.parse("2026-10-22T21:15:00Z"), ZoneOffset.UTC);
        eventPublisher = new EventPublisher(outboxEventRepository, rabbitMQProperties, objectMapper, fixedClock);
    }

    @Test
    void enqueuesStudentCreatedEventInOutboxWithPortuguesePayload() throws Exception {
        UUID studentId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Student student = new Student();
        student.setId(studentId);
        student.setName("Maria Silva");
        student.setMonthlyFee(new BigDecimal("450.50"));
        student.setDueDate(10);
        student.setActive(true);

        eventPublisher.publishStudentCreated(student, userId);

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(captor.capture());

        OutboxEvent saved = captor.getValue();
        assertThat(saved.getAggregateType()).isEqualTo("STUDENT");
        assertThat(saved.getAggregateId()).isEqualTo(studentId);
        assertThat(saved.getEventType()).isEqualTo("ALUNO_CRIADO");
        assertThat(saved.getExchangeName()).isEqualTo("aluno.exchange");
        assertThat(saved.getRoutingKey()).isEqualTo("aluno.criado");
        assertThat(saved.getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(saved.getAttempts()).isZero();
        assertThat(saved.getCreatedAt()).isEqualTo(Instant.parse("2026-10-22T21:15:00Z"));
        assertThat(saved.getNextAttemptAt()).isEqualTo(Instant.parse("2026-10-22T21:15:00Z"));

        JsonNode json = objectMapper.readTree(saved.getPayload());
        assertThat(json.get("id").asText()).isEqualTo(saved.getId().toString());
        assertThat(json.get("alunoId").asText()).isEqualTo(studentId.toString());
        assertThat(json.get("usuarioId").asText()).isEqualTo(userId.toString());
        assertThat(json.get("nome").asText()).isEqualTo("Maria Silva");
        assertThat(json.get("valorMensalidade").decimalValue()).isEqualByComparingTo(new BigDecimal("450.50"));
        assertThat(json.get("diaVencimento").asInt()).isEqualTo(10);
        assertThat(json.get("ativo").asBoolean()).isTrue();
        assertThat(json.get("tipo").asText()).isEqualTo("ALUNO_CRIADO");
        assertThat(json.get("timestamp").asText()).isEqualTo("2026-10-22T21:15:00");
    }

    @Test
    void enqueuesStudentUpdatedAndDeactivatedWithExpectedRoutingKeys() {
        Student student = new Student();
        student.setId(UUID.randomUUID());
        student.setName("João");
        student.setMonthlyFee(new BigDecimal("300.00"));
        student.setDueDate(5);
        student.setActive(false);

        eventPublisher.publishStudentUpdated(student, UUID.randomUUID());
        eventPublisher.publishStudentDeactivated(student, UUID.randomUUID());

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository, org.mockito.Mockito.times(2)).save(captor.capture());

        assertThat(captor.getAllValues())
                .extracting(OutboxEvent::getEventType, OutboxEvent::getRoutingKey)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("ALUNO_ATUALIZADO", "aluno.atualizado"),
                        org.assertj.core.groups.Tuple.tuple("ALUNO_INATIVADO", "aluno.inativado")
                );
    }

    @Test
    void throwsWhenExchangeOrRoutingKeyMissing() {
        rabbitMQProperties.getExchanges().setAluno(" ");
        Student student = new Student();
        student.setId(UUID.randomUUID());

        assertThatThrownBy(() -> eventPublisher.publishStudentCreated(student, UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be configured");

        verifyNoInteractions(outboxEventRepository);
    }
}
