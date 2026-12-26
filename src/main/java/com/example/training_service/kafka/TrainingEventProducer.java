package com.example.training_service.kafka;

import com.example.training_service.event.TrainingCreatedEvent;
import com.example.training_service.event.TrainingNotificationEvent;
import com.example.training_service.event.TrainingStatusChangedEvent;
import com.example.training_service.outbox.OutboxEvent;
import com.example.training_service.outbox.OutboxEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class TrainingEventProducer {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public TrainingEventProducer(OutboxEventRepository outboxEventRepository, ObjectMapper objectMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void sendTrainingCreated(TrainingCreatedEvent event) {
        String key = event.getTrainingId().toString();
        enqueue(KafkaTopics.TRAINING_CREATED, key, event);
        enqueue(KafkaTopics.TRAINING_NOTIFICATIONS, key,
                new TrainingNotificationEvent(
                        event.getUserId(), null, event.getTrainingName(),
                        event.getTrainingDate().toString(), "PLANNED", null, java.util.List.of()));
    }

    @Transactional
    public void sendTrainingStatusChanged(TrainingStatusChangedEvent event) {
        String key = event.getTrainingId().toString();
        enqueue(KafkaTopics.TRAINING_STATUS_CHANGED, key, event);
    }

    private void enqueue(String topic, String key, Object payload) {
        try {
            OutboxEvent outboxEvent = new OutboxEvent();
            outboxEvent.setTopic(topic);
            outboxEvent.setKey(key);
            outboxEvent.setPayload(objectMapper.writeValueAsString(payload));
            outboxEventRepository.save(outboxEvent);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize event for topic " + topic, exception);
        }
    }
}
