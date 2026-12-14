package com.example.training_service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Workout catalogue item")
public class WorkoutDTO {

    @Schema(description = "Unique workout identifier", accessMode = Schema.AccessMode.READ_ONLY)
    private UUID id;

    @NotBlank(message = "Workout name must not be blank")
    @Size(min = 2, max = 128, message = "Workout name must be between 2 and 128 characters")
    private String name;

    @Size(max = 1024, message = "Description must not exceed 1024 characters")
    private String description;

    @NotBlank(message = "Difficulty level must not be blank")
    @Size(max = 32, message = "Difficulty level must not exceed 32 characters")
    private String difficultyLevel;

    @Min(value = 0, message = "Estimated calories burned must not be negative")
    private Integer estimatedCaloriesBurned;

    @Schema(accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime createdAt;

    @Schema(accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime updatedAt;
}
