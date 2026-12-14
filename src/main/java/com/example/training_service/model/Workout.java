package com.example.training_service.model;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "workouts", indexes = @Index(name = "idx_workouts_difficulty_level", columnList = "difficulty_level"))
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Workout {
    @Id
    @GeneratedValue
    private UUID id;
    @Column(nullable = false, length = 128)
    private String name;
    @Column(columnDefinition = "TEXT")
    private String description;
    @Column(name = "difficulty_level", nullable = false, length = 32)
    private String difficultyLevel;
    @Column(name = "estimated_calories_burned")
    private Integer estimatedCaloriesBurned;
    @CreatedDate
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @LastModifiedDate
    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
