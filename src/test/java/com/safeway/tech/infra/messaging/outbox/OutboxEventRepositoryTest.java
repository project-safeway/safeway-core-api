package com.safeway.tech.infra.messaging.outbox;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class OutboxEventRepositoryTest {

    @Autowired
    private OutboxEventRepository repository;

    @Test
    void findsOnlyDuePendingEventsInCreationOrder() {
        Instant now = Instant.parse("2026-10-22T21:15:00Z");

        OutboxEvent olderDue = OutboxEvent.pending(
                UUID.randomUUID(), "STUDENT", UUID.randomUUID(), "ALUNO_CRIADO",
                "aluno.exchange", "aluno.criado", "{\"seq\":1}", now.minusSeconds(30)
        );
        OutboxEvent newerDue = OutboxEvent.pending(
                UUID.randomUUID(), "STUDENT", UUID.randomUUID(), "ALUNO_ATUALIZADO",
                "aluno.exchange", "aluno.atualizado", "{\"seq\":2}", now.minusSeconds(10)
        );
        OutboxEvent futureRetry = OutboxEvent.pending(
                UUID.randomUUID(), "STUDENT", UUID.randomUUID(), "ALUNO_ATUALIZADO",
                "aluno.exchange", "aluno.atualizado", "{\"seq\":3}", now.minusSeconds(20)
        );
        futureRetry.setNextAttemptAt(now.plusSeconds(60));

        OutboxEvent alreadySent = OutboxEvent.pending(
                UUID.randomUUID(), "STUDENT", UUID.randomUUID(), "ALUNO_CRIADO",
                "aluno.exchange", "aluno.criado", "{\"seq\":4}", now.minusSeconds(40)
        );
        alreadySent.markSent(now.minusSeconds(35));

        repository.saveAllAndFlush(List.of(newerDue, futureRetry, alreadySent, olderDue));

        List<OutboxEvent> due = repository.findDueEventsForUpdate(
                OutboxEventStatus.PENDING, now, PageRequest.of(0, 10)
        );

        assertThat(due)
                .extracting(OutboxEvent::getId)
                .containsExactly(olderDue.getId(), newerDue.getId());
    }

    @Test
    void deletesOnlySentEventsOlderThanCutoff() {
        Instant now = Instant.parse("2026-10-22T21:15:00Z");
        Instant cutoff = now.minusSeconds(86400);

        OutboxEvent oldSent = OutboxEvent.pending(
                UUID.randomUUID(), "STUDENT", UUID.randomUUID(), "ALUNO_CRIADO",
                "aluno.exchange", "aluno.criado", "{}", cutoff.minusSeconds(100)
        );
        oldSent.markSent(cutoff.minusSeconds(10));

        OutboxEvent recentSent = OutboxEvent.pending(
                UUID.randomUUID(), "STUDENT", UUID.randomUUID(), "ALUNO_CRIADO",
                "aluno.exchange", "aluno.criado", "{}", now.minusSeconds(100)
        );
        recentSent.markSent(now.minusSeconds(10));

        OutboxEvent pending = OutboxEvent.pending(
                UUID.randomUUID(), "STUDENT", UUID.randomUUID(), "ALUNO_CRIADO",
                "aluno.exchange", "aluno.criado", "{}", cutoff.minusSeconds(200)
        );

        repository.saveAllAndFlush(List.of(oldSent, recentSent, pending));

        int deleted = repository.deleteByStatusAndProcessedAtBefore(OutboxEventStatus.SENT, cutoff);

        assertThat(deleted).isEqualTo(1);
        assertThat(repository.findById(oldSent.getId())).isEmpty();
        assertThat(repository.findById(recentSent.getId())).isPresent();
        assertThat(repository.findById(pending.getId())).isPresent();
    }
}
