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
@Schema(description = "Fitness catalogue item")
public class FitnessDTO {

    @Schema(description = "Unique fitness item identifier", accessMode = Schema.AccessMode.READ_ONLY)
    private UUID id;

    @NotBlank(message = "Fitness name must not be blank")
    @Size(min = 2, max = 128, message = "Fitness name must be between 2 and 128 characters")
    private String name;

    @Size(max = 1024, message = "Description must not exceed 1024 characters")
    private String description;

    @NotBlank(message = "Fitness category must not be blank")
    @Size(max = 64, message = "Fitness category must not exceed 64 characters")
    private String category;

    @Min(value = 1, message = "Duration must be at least 1 minute")
    private Integer durationMinutes;

    @Schema(accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime createdAt;

    @Schema(accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime updatedAt;
}
