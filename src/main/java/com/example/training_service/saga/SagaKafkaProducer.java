package com.example.training_service.saga;

import com.example.training_service.kafka.KafkaTopics;
import com.example.training_service.outbox.OutboxEvent;
import com.example.training_service.outbox.OutboxEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class SagaKafkaProducer {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public void publishCabinetResponse(CabinetResponseEvent response) {
        try {
            OutboxEvent event = new OutboxEvent();
            event.setTopic(KafkaTopics.SAGA_CABINET_RESPONSE);
            event.setKey(response.getCorrelationId());
            event.setPayload(objectMapper.writeValueAsString(response));
            outboxEventRepository.save(event);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize saga.cabinet.response", exception);
        }
    }
}
