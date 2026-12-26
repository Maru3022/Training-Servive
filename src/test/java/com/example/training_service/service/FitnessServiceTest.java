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
    @Mock private FitnessRepository fitnessRepository;
    @InjectMocks private FitnessService fitnessService;

    @Test
    void createPersistsFitnessFieldsAndReturnsSavedItem() {
        UUID id = UUID.randomUUID();
        FitnessDTO request = FitnessDTO.builder()
                .name("Strength training").description("Progressive strength workout")
                .category("STRENGTH").durationMinutes(45).build();

        when(fitnessRepository.save(any(Fitness.class))).thenAnswer(invocation -> {
            Fitness value = invocation.getArgument(0);
            value.setId(id);
            return value;
        });

        FitnessDTO result = fitnessService.create(request);
        ArgumentCaptor<Fitness> captor = ArgumentCaptor.forClass(Fitness.class);
        verify(fitnessRepository).save(captor.capture());

        assertEquals("Strength training", captor.getValue().getName());
        assertEquals("STRENGTH", captor.getValue().getCategory());
        assertEquals(45, captor.getValue().getDurationMinutes());
        assertEquals(id, result.getId());
    }
}
