package com.example.training_service.repository;

import com.example.training_service.model.Workout;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface WorkoutRepository extends JpaRepository<Workout, UUID> {

    Page<Workout> findByDifficultyLevel(String difficultyLevel, Pageable pageable);
}
