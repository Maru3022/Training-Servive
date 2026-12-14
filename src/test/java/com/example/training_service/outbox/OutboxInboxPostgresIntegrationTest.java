package com.example.training_service.outbox;

import com.example.training_service.inbox.InboxEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true",
        "spring.flyway.baseline-on-migrate=true"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(OutboxClaimService.class)
class OutboxInboxPostgresIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private InboxEventRepository inboxEventRepository;

    @Autowired
    private OutboxClaimService outboxClaimService;

    @DynamicPropertySource
    static void configurePostgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
    }

    @Test
    void claimsOutboxRowsAndMovesExhaustedEventsToDeadLetterState() {
        OutboxEvent event = new OutboxEvent();
        event.setTopic("test.outbox");
        event.setKey("terminal-event");
        event.setPayload("{\"eventId\":\"terminal-event\"}");
        event.setMaxRetries(1);
        OutboxEvent saved = outboxEventRepository.saveAndFlush(event);

        List<OutboxEvent> claimed = outboxClaimService.claimBatch(10);

        assertThat(claimed).extracting(OutboxEvent::getId).contains(saved.getId());
        assertThat(outboxEventRepository.findById(saved.getId()))
                .get()
                .extracting(OutboxEvent::getStatus, OutboxEvent::getRetryCount)
                .containsExactly(Status.PROCESSING, 1);

        String claimToken = claimed.stream()
                .filter(item -> item.getId().equals(saved.getId()))
                .findFirst().orElseThrow().getClaimToken();
        outboxClaimService.markFailed(saved.getId(), claimToken,
                new IllegalStateException("broker unavailable"));

        OutboxEvent failed = outboxEventRepository.findById(saved.getId()).orElseThrow();
        assertThat(failed.getStatus()).isEqualTo(Status.DEAD);
        assertThat(failed.getNextRetryAt()).isNull();
        assertThat(failed.getLastError()).contains("broker unavailable");
        assertThat(outboxClaimService.claimBatch(10)).isEmpty();
    }

    @Test
    void doesNotImmediatelyReclaimAnEventWaitingForBackoff() {
        OutboxEvent event = new OutboxEvent();
        event.setTopic("test.outbox");
        event.setKey("retry-event");
        event.setPayload("{\"eventId\":\"retry-event\"}");
        event.setMaxRetries(3);
        OutboxEvent saved = outboxEventRepository.saveAndFlush(event);

        List<OutboxEvent> claimed = outboxClaimService.claimBatch(10);
        String claimToken = claimed.stream()
                .filter(item -> item.getId().equals(saved.getId()))
                .findFirst().orElseThrow().getClaimToken();
        outboxClaimService.markFailed(saved.getId(), claimToken,
                new IllegalStateException("temporary failure"));

        OutboxEvent retry = outboxEventRepository.findById(saved.getId()).orElseThrow();
        assertThat(retry.getStatus()).isEqualTo(Status.RETRY_WAIT);
        assertThat(retry.getNextRetryAt()).isAfter(LocalDateTime.now());
        assertThat(outboxClaimService.claimBatch(10)).isEmpty();
    }

    @Test
    void inboxInsertIsIdempotentUnderPostgresUniqueConstraint() {
        assertThat(inboxEventRepository.insertIfAbsent("same-event-id", "saga.test")).isEqualTo(1);
        assertThat(inboxEventRepository.insertIfAbsent("same-event-id", "saga.test")).isZero();
        assertThat(inboxEventRepository.count()).isEqualTo(1);
    }

    @Test
    void expiredProcessingLeaseCanBeClaimedAgain() {
        OutboxEvent event = new OutboxEvent();
        event.setTopic("test.outbox");
        event.setKey("abandoned-event");
        event.setPayload("{\"eventId\":\"abandoned-event\"}");
        event.setStatus(Status.PROCESSING);
        event.setRetryCount(1);
        event.setLockedUntil(LocalDateTime.now().minusSeconds(1));
        event.setClaimToken("expired-claim");
        OutboxEvent saved = outboxEventRepository.saveAndFlush(event);

        List<OutboxEvent> claimed = outboxClaimService.claimBatch(10);
        OutboxEvent newClaim = claimed.stream()
                .filter(item -> item.getId().equals(saved.getId()))
                .findFirst().orElseThrow();

        assertThat(newClaim.getRetryCount()).isEqualTo(2);
        assertThat(newClaim.getClaimToken()).isNotBlank().isNotEqualTo("expired-claim");
        assertThat(outboxClaimService.markSent(saved.getId(), "expired-claim")).isFalse();
        assertThat(outboxClaimService.markFailed(saved.getId(), "expired-claim",
                new IllegalStateException("stale worker"))).isFalse();

        OutboxEvent stillOwned = outboxEventRepository.findById(saved.getId()).orElseThrow();
        assertThat(stillOwned.getStatus()).isEqualTo(Status.PROCESSING);
        assertThat(stillOwned.getClaimToken()).isEqualTo(newClaim.getClaimToken());
    }
}
