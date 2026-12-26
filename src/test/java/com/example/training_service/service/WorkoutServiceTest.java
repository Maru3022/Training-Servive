package com.example.training_service.service;

import com.example.training_service.dto.WorkoutDTO;
import com.example.training_service.model.Workout;
import com.example.training_service.repository.WorkoutRepository;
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
class WorkoutServiceTest {
    @Mock private WorkoutRepository workoutRepository;
    @InjectMocks private WorkoutService workoutService;

    @Test
    void createPersistsWorkoutFieldsAndReturnsSavedItem() {
        UUID id = UUID.randomUUID();
        WorkoutDTO request = WorkoutDTO.builder()
                .name("Interval circuit").description("Full body interval session")
                .difficultyLevel("INTERMEDIATE").estimatedCaloriesBurned(320).build();

        when(workoutRepository.save(any(Workout.class))).thenAnswer(invocation -> {
            Workout value = invocation.getArgument(0);
            value.setId(id);
            return value;
        });

        WorkoutDTO result = workoutService.create(request);
        ArgumentCaptor<Workout> captor = ArgumentCaptor.forClass(Workout.class);
        verify(workoutRepository).save(captor.capture());

        assertEquals("Interval circuit", captor.getValue().getName());
        assertEquals("INTERMEDIATE", captor.getValue().getDifficultyLevel());
        assertEquals(320, captor.getValue().getEstimatedCaloriesBurned());
        assertEquals(id, result.getId());
    }
}
