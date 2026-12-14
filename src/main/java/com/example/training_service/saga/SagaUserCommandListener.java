package com.example.training_service.saga;

import com.example.training_service.inbox.InboxDeduplicationService;
import com.example.training_service.outbox.OutboxEvent;
import com.example.training_service.outbox.OutboxEventRepository;
import com.example.training_service.service.UserService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class SagaUserCommandListener {

    private static final String TOPIC = "saga-user-command";
    private static final String RESPONSE_TOPIC = "saga-user-response";

    private final UserService userService;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final InboxDeduplicationService inboxDeduplicationService;

    @KafkaListener(topics = TOPIC, containerFactory = "sagaKafkaListenerContainerFactory",
            groupId = "training-service-saga")
    @Transactional
    public void onCommand(SagaCommandEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("Saga command is required");
        }
        if (!"ROLLBACK".equals(event.getStatus())) {
            log.debug("Ignoring unsupported USER saga command status={} sagaId={}",
                    event.getStatus(), event.getSagaId());
            return;
        }
        if (event.getSagaId() == null || event.getSagaId().isBlank()) {
            throw new IllegalArgumentException("sagaId is required for USER rollback");
        }

        Object userIdRaw = event.getData() != null ? event.getData().get("userId") : null;
        if (userIdRaw == null) {
            throw new IllegalArgumentException("ROLLBACK saga command must contain userId");
        }

        String identity = event.getEventId();
        if (identity == null || identity.isBlank()) {
            identity = event.getSagaId() + ":" + event.getStep() + ":" + event.getStatus();
        }
        if (!inboxDeduplicationService.markIfFirst(TOPIC, identity)) {
            log.info("Ignoring duplicate USER rollback command: sagaId={}", event.getSagaId());
            return;
        }

        UUID userId;
        try {
            userId = UUID.fromString(userIdRaw.toString());
        } catch (IllegalArgumentException invalidUserId) {
            throw new IllegalArgumentException("Saga USER rollback contains an invalid userId", invalidUserId);
        }

        userService.softDelete(userId);
        publishResponse(event, userId);
        log.info("User {} soft-deleted as compensation for saga {}", userId, event.getSagaId());
    }

    private void publishResponse(SagaCommandEvent command, UUID userId) {
        try {
            SagaResponseEvent response = new SagaResponseEvent();
            response.setEventId(UUID.randomUUID().toString());
            response.setSagaId(command.getSagaId());
            response.setStep("USER");
            response.setStatus("ROLLBACK_DONE");
            response.setData(Map.of("userId", userId.toString()));

            OutboxEvent outboxEvent = new OutboxEvent();
            outboxEvent.setTopic(RESPONSE_TOPIC);
            outboxEvent.setKey(command.getSagaId());
            outboxEvent.setPayload(objectMapper.writeValueAsString(response));
            outboxEventRepository.save(outboxEvent);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize saga-user-response", exception);
        }
    }
}
