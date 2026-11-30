package com.example.training_service.outbox;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class OutboxProcessor {

    private static final int MAX_RETRIES = 5;
    private static final int BATCH_SIZE = 50;

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Scheduled(fixedDelay = 3000)
    @Transactional
    public void processOutbox() {
        List<OutboxEvent> pending = outboxEventRepository.findByStatusOrderByCreatedAt(Status.PENDING, org.springframework.data.domain.PageRequest.of(0, BATCH_SIZE));
        List<OutboxEvent> retryable = outboxEventRepository.findRetryableFailed(LocalDateTime.now(), org.springframework.data.domain.PageRequest.of(0, BATCH_SIZE));

        List<OutboxEvent> toProcess = new ArrayList<>(pending);
        toProcess.addAll(retryable);

        for (OutboxEvent event : toProcess) {
            if (event.getRetryCount() == null) {
                event.setRetryCount(0);
            }
            if (event.getRetryCount() >= MAX_RETRIES) {
                event.setStatus(Status.FAILED);
                event.setNextRetryAt(null);
                outboxEventRepository.save(event);
                log.error("Outbox event {} exceeded max retries, marked FAILED", event.getId());
                continue;
            }
            try {
                kafkaTemplate.send(event.getTopic(), event.getKey(), event.getPayload()).get();
                event.setStatus(Status.SENT);
                event.setProcessedAt(LocalDateTime.now());
                event.setNextRetryAt(null);
                outboxEventRepository.save(event);
                log.info("Outbox event {} sent to {}", event.getId(), event.getTopic());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Outbox publishing interrupted", e);
            } catch (Exception e) {
                int nextRetry = event.getRetryCount() + 1;
                event.setRetryCount(nextRetry);
                event.setStatus(Status.FAILED);
                long backoffSeconds = (long) Math.pow(2, nextRetry);
                event.setNextRetryAt(LocalDateTime.now().plusSeconds(backoffSeconds));
                outboxEventRepository.save(event);
                log.error("Error sending outbox event {}: {}", event.getId(), e.getMessage());
            }
        }
    }
}