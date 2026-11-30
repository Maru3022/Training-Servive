package com.example.training_service.saga;

import com.example.training_service.kafka.KafkaTopics;
import com.example.training_service.outbox.OutboxEvent;
import com.example.training_service.outbox.OutboxEventRepository;
import com.example.training_service.outbox.Status;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class SagaKafkaProducer {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public void publishCabinetResponse(CabinetResponseEvent response) {
        try {
            String payload = objectMapper.writeValueAsString(response);
            OutboxEvent event = new OutboxEvent();
            event.setTopic(KafkaTopics.SAGA_CABINET_RESPONSE);
            event.setKey(response.getCorrelationId());
            event.setPayload(payload);
            event.setStatus(Status.PENDING);
            
            outboxEventRepository.save(event);
            log.info("Saved outbox event for saga.cabinet.response: correlationId={}, success={}", 
                    response.getCorrelationId(), response.isSuccess());
        } catch (Exception ex) {
            log.error("Failed to save outbox event for saga.cabinet.response for correlationId={}: {}", 
                    response.getCorrelationId(), ex.getMessage(), ex);
            throw new RuntimeException("Failed to save outbox event", ex);
        }
    }
}
