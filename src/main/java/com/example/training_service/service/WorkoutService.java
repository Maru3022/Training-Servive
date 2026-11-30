package com.example.training_service.service;

import com.example.training_service.dto.WorkoutDTO;
import com.example.training_service.exception.EntityNotFoundException;
import com.example.training_service.model.Workout;
import com.example.training_service.repository.WorkoutRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class WorkoutService {

    private static final Logger log = LoggerFactory.getLogger(WorkoutService.class);

    private final WorkoutRepository workoutRepository;

    public WorkoutService(WorkoutRepository workoutRepository) {
        this.workoutRepository = workoutRepository;
    }

    @Transactional
    public WorkoutDTO create(WorkoutDTO dto) {
        Workout workout = Workout.builder()
                .name(dto.getName())
                .description(dto.getDescription())
                .difficultyLevel(dto.getDifficultyLevel())
                .estimatedCaloriesBurned(dto.getEstimatedCaloriesBurned())
                .build();
        return toDTO(workoutRepository.save(workout));
    }

    @Transactional(readOnly = true)
    public WorkoutDTO getById(UUID id) {
        return toDTO(findOrThrow(id));
    }

    @Transactional(readOnly = true)
    public Page<WorkoutDTO> getAll(Pageable pageable) {
        return workoutRepository.findAll(pageable).map(this::toDTO);
    }

    @Transactional(readOnly = true)
    public Page<WorkoutDTO> getByDifficulty(String difficultyLevel, Pageable pageable) {
        return workoutRepository.findByDifficultyLevel(difficultyLevel, pageable).map(this::toDTO);
    }

    @Transactional
    public WorkoutDTO update(UUID id, WorkoutDTO dto) {
        Workout workout = findOrThrow(id);
        workout.setName(dto.getName());
        workout.setDescription(dto.getDescription());
        workout.setDifficultyLevel(dto.getDifficultyLevel());
        workout.setEstimatedCaloriesBurned(dto.getEstimatedCaloriesBurned());
        return toDTO(workoutRepository.save(workout));
    }

    @Transactional
    public void delete(UUID id) {
        if (!workoutRepository.existsById(id)) {
            throw new EntityNotFoundException("Workout", id);
        }
        workoutRepository.deleteById(id);
    }

    private Workout findOrThrow(UUID id) {
        return workoutRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Workout", id));
    }

    public WorkoutDTO toDTO(Workout workout) {
        return WorkoutDTO.builder()
                .id(workout.getId())
                .name(workout.getName())
                .description(workout.getDescription())
                .difficultyLevel(workout.getDifficultyLevel())
                .estimatedCaloriesBurned(workout.getEstimatedCaloriesBurned())
                .createdAt(workout.getCreatedAt())
                .updatedAt(workout.getUpdatedAt())
                .build();
    }
}
