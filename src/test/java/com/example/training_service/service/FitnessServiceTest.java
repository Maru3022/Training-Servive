package com.example.training_service.service;

import com.example.training_service.dto.FitnessDTO;
import com.example.training_service.model.Fitness;
import com.example.training_service.repository.FitnessRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FitnessServiceTest {

    @Mock
    private FitnessRepository fitnessRepository;

    @InjectMocks
    private FitnessService fitnessService;

    @Test
    void createPersistsAllFitnessFieldsAndReturnsTheSavedItem() {
        UUID id = UUID.randomUUID();
        FitnessDTO request = FitnessDTO.builder()
                .name("Strength training")
                .description("Progressive strength workout")
                .category("STRENGTH")
                .durationMinutes(45)
                .build();

        when(fitnessRepository.save(any(Fitness.class))).thenAnswer(invocation -> {
            Fitness fitness = invocation.getArgument(0);
            fitness.setId(id);
            return fitness;
        });

        FitnessDTO result = fitnessService.create(request);

        ArgumentCaptor<Fitness> captor = ArgumentCaptor.forClass(Fitness.class);
        verify(fitnessRepository).save(captor.capture());
        Fitness persisted = captor.getValue();

        assertEquals("Strength training", persisted.getName());
        assertEquals("Progressive strength workout", persisted.getDescription());
        assertEquals("STRENGTH", persisted.getCategory());
        assertEquals(45, persisted.getDurationMinutes());
        assertEquals(id, result.getId());
        assertEquals("STRENGTH", result.getCategory());
    }
}
