package com.example.training_service.saga;

import com.example.training_service.inbox.InboxDeduplicationService;
import com.example.training_service.kafka.KafkaTopics;
import com.example.training_service.model.TrainingCabinet;
import com.example.training_service.model.TrainingCabinetStatus;
import com.example.training_service.repository.TrainingCabinetRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
public class TrainingCabinetSagaConsumer {

    private final TrainingCabinetRepository cabinetRepository;
    private final SagaKafkaProducer kafkaProducer;
    private final InboxDeduplicationService inboxDeduplicationService;

    @KafkaListener(topics = KafkaTopics.SAGA_CABINET_CREATE,
            containerFactory = "sagaKafkaListenerContainerFactory",
            groupId = "training-service-saga")
    @Transactional
    public void handleCreateCabinet(CabinetCommandEvent event) {
        if (event == null || event.getCorrelationId() == null || event.getUserId() == null) {
            throw new IllegalArgumentException("correlationId and userId are required");
        }

        if (!inboxDeduplicationService.markIfFirst(
                KafkaTopics.SAGA_CABINET_CREATE, event.getCorrelationId())) {
            log.info("Ignoring duplicate saga cabinet create event: correlationId={}", event.getCorrelationId());
            return;
        }

        var existingCabinet = cabinetRepository.findByCorrelationId(event.getCorrelationId());
        if (existingCabinet.isPresent()) {
            TrainingCabinet cabinet = existingCabinet.get();
            kafkaProducer.publishCabinetResponse(CabinetResponseEvent.builder()
                    .correlationId(event.getCorrelationId())
                    .userId(event.getUserId())
                    .cabinetId(cabinet.getId())
                    .success(true)
                    .build());
            return;
        }

        if (cabinetRepository.existsByUserId(event.getUserId())) {
            kafkaProducer.publishCabinetResponse(CabinetResponseEvent.builder()
                    .correlationId(event.getCorrelationId())
                    .userId(event.getUserId())
                    .success(false)
                    .errorMessage("User already has a training cabinet")
                    .build());
            return;
        }

        TrainingCabinet cabinet = TrainingCabinet.builder()
                .correlationId(event.getCorrelationId())
                .userId(event.getUserId())
                .status(TrainingCabinetStatus.ACTIVE)
                .build();

        TrainingCabinet savedCabinet = cabinetRepository.save(cabinet);
        kafkaProducer.publishCabinetResponse(CabinetResponseEvent.builder()
                .correlationId(event.getCorrelationId())
                .userId(event.getUserId())
                .cabinetId(savedCabinet.getId())
                .success(true)
                .build());
    }

    @KafkaListener(topics = KafkaTopics.SAGA_CABINET_COMPENSATE,
            containerFactory = "sagaKafkaListenerContainerFactory",
            groupId = "training-service-saga")
    @Transactional
    public void handleCompensation(CompensationEvent event) {
        if (event == null || event.getCorrelationId() == null || event.getCorrelationId().isBlank()) {
            throw new IllegalArgumentException("correlationId is required for cabinet compensation");
        }

        if (!inboxDeduplicationService.markIfFirst(
                KafkaTopics.SAGA_CABINET_COMPENSATE, event.getCorrelationId())) {
            log.info("Ignoring duplicate saga cabinet compensation: correlationId={}", event.getCorrelationId());
            return;
        }

        cabinetRepository.findByCorrelationId(event.getCorrelationId()).ifPresent(cabinet -> {
            cabinet.setStatus(TrainingCabinetStatus.DELETED);
            cabinetRepository.save(cabinet);
            log.info("Compensated training cabinet {} for correlationId={}",
                    cabinet.getId(), event.getCorrelationId());
        });
    }
}
