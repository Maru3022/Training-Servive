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

    @Mock
    private WorkoutRepository workoutRepository;

    @InjectMocks
    private WorkoutService workoutService;

    @Test
    void createPersistsAllWorkoutFieldsAndReturnsTheSavedItem() {
        UUID id = UUID.randomUUID();
        WorkoutDTO request = WorkoutDTO.builder()
                .name("Interval circuit")
                .description("Full body interval session")
                .difficultyLevel("INTERMEDIATE")
                .estimatedCaloriesBurned(320)
                .build();

        when(workoutRepository.save(any(Workout.class))).thenAnswer(invocation -> {
            Workout workout = invocation.getArgument(0);
            workout.setId(id);
            return workout;
        });

        WorkoutDTO result = workoutService.create(request);

        ArgumentCaptor<Workout> captor = ArgumentCaptor.forClass(Workout.class);
        verify(workoutRepository).save(captor.capture());
        Workout persisted = captor.getValue();

        assertEquals("Interval circuit", persisted.getName());
        assertEquals("Full body interval session", persisted.getDescription());
        assertEquals("INTERMEDIATE", persisted.getDifficultyLevel());
        assertEquals(320, persisted.getEstimatedCaloriesBurned());
        assertEquals(id, result.getId());
        assertEquals(320, result.getEstimatedCaloriesBurned());
    }
}
