package com.example.training_service.outbox;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class OutboxProcessor {

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Value("${fitflow.outbox.dlt-topic:training.outbox.DLT}")
    private String deadLetterTopic;

    @Value("${fitflow.outbox.send-timeout-ms:10000}")
    private long sendTimeoutMs = 10_000L;

    @Value("${fitflow.outbox.retry-base-delay-seconds:5}")
    private long retryBaseDelaySeconds = 5L;

    @Scheduled(fixedDelayString = "${fitflow.outbox.poll-interval-ms:3000}")
    @Transactional
    public void processOutbox() {
        List<OutboxEvent> pending = outboxEventRepository.findDuePending(
                Status.PENDING, LocalDateTime.now(), org.springframework.data.domain.PageRequest.of(0, 50));
        for (OutboxEvent event : pending) {
            if (event.getRetryCount() >= event.getMaxRetries()) {
                publishDeadLetter(event);
                continue;
            }
            try {
                kafkaTemplate.send(event.getTopic(), event.getKey(), event.getPayload())
                        .get(sendTimeoutMs, TimeUnit.MILLISECONDS);
                event.setStatus(Status.SENT);
                event.setProcessedAt(LocalDateTime.now());
                event.setNextAttemptAt(null);
                event.setErrorMessage(null);
                outboxEventRepository.save(event);
                log.info("Outbox event {} sent to {}", event.getId(), event.getTopic());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Outbox publishing interrupted", e);
            } catch (Exception e) {
                recordPublishFailure(event, e);
            }
        }
    }

    private void recordPublishFailure(OutboxEvent event, Exception failure) {
        int attempts = event.getRetryCount() + 1;
        event.setRetryCount(attempts);
        event.setErrorMessage(safeMessage(failure));

        if (attempts >= event.getMaxRetries()) {
            publishDeadLetter(event);
            return;
        }

        long multiplier = 1L << Math.min(attempts - 1, 6);
        long delay = Math.min(300L, Math.max(1L, retryBaseDelaySeconds) * multiplier);
        event.setStatus(Status.PENDING);
        event.setNextAttemptAt(LocalDateTime.now().plusSeconds(delay));
        event.setProcessedAt(null);
        outboxEventRepository.save(event);
        log.warn("Outbox event {} failed; retry {}/{} scheduled in {} seconds",
                event.getId(), attempts, event.getMaxRetries(), delay);
    }

    private void publishDeadLetter(OutboxEvent event) {
        try {
            ProducerRecord<String, String> deadLetter = new ProducerRecord<>(
                    deadLetterTopic, event.getKey(), event.getPayload());
            deadLetter.headers().add("outbox-event-id",
                    String.valueOf(event.getId()).getBytes(StandardCharsets.UTF_8));
            deadLetter.headers().add("original-topic", event.getTopic().getBytes(StandardCharsets.UTF_8));
            deadLetter.headers().add("failure-reason",
                    safeMessage(event.getErrorMessage()).getBytes(StandardCharsets.UTF_8));
            kafkaTemplate.send(deadLetter).get(sendTimeoutMs, TimeUnit.MILLISECONDS);

            event.setStatus(Status.DEAD_LETTER);
            event.setProcessedAt(LocalDateTime.now());
            event.setNextAttemptAt(null);
            outboxEventRepository.save(event);
            log.error("Outbox event {} exhausted retries and was published to {}",
                    event.getId(), deadLetterTopic);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Outbox dead-letter publishing interrupted", e);
        } catch (Exception deadLetterFailure) {
            event.setStatus(Status.PENDING);
            event.setNextAttemptAt(LocalDateTime.now().plusSeconds(Math.max(5L, retryBaseDelaySeconds)));
            event.setProcessedAt(null);
            event.setErrorMessage("DLT publish failed: " + safeMessage(deadLetterFailure));
            outboxEventRepository.save(event);
            log.error("Could not publish exhausted outbox event {} to DLT; will retry DLT publication",
                    event.getId(), deadLetterFailure);
        }
    }

    private String safeMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            return exception.getClass().getSimpleName();
        }
        return message.length() <= 1000 ? message : message.substring(0, 1000);
    }

    private String safeMessage(String message) {
        if (message == null || message.isBlank()) {
            return "Outbox retry budget exhausted";
        }
        return message.length() <= 1000 ? message : message.substring(0, 1000);
    }
}
