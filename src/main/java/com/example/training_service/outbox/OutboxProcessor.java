package com.example.training_service.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
@ConditionalOnExpression("!'" + "$" + "{spring.kafka.bootstrap-servers:}'.trim().isEmpty()")
public class OutboxProcessor {

    private static final Logger log = LoggerFactory.getLogger(OutboxProcessor.class);
    private static final int BATCH_SIZE = 10;
    private static final long SEND_TIMEOUT_SECONDS = 20;

    private final OutboxClaimService outboxClaimService;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxProcessor(
            OutboxClaimService outboxClaimService,
            @Qualifier("outboxKafkaTemplate") KafkaTemplate<String, String> kafkaTemplate) {
        this.outboxClaimService = outboxClaimService;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedDelay = 1000L)
    public void processOutbox() {
        List<OutboxEvent> claimed = outboxClaimService.claimBatch(BATCH_SIZE);
        for (OutboxEvent event : claimed) {
            try {
                SendResult<String, String> result = kafkaTemplate
                        .send(event.getTopic(), event.getKey(), event.getPayload())
                        .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                if (!outboxClaimService.markSent(event.getId(), event.getClaimToken())) {
                    log.warn("Outbox event {} was delivered by a stale lease; the current claim was left unchanged",
                            event.getId());
                    continue;
                }
                log.info("Outbox event {} delivered to {} at partition {} offset {}",
                        event.getId(), event.getTopic(),
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                log.warn("Outbox publishing interrupted; event {} will be reclaimed after its lease expires",
                        event.getId());
                return;
            } catch (Exception failure) {
                boolean updated = outboxClaimService.markFailed(event.getId(), event.getClaimToken(), failure);
                if (updated) {
                    log.error("Outbox event {} failed; retry state persisted", event.getId(), failure);
                } else {
                    log.warn("Ignoring failure from stale Outbox lease for event {}", event.getId());
                }
            }
        }
    }
}
