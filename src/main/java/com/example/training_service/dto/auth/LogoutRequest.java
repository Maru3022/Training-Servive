package com.example.training_service.dto.auth;

import jakarta.validation.constraints.NotBlank;

public record LogoutRequest(
        @NotBlank(message = "refreshToken is required") String refreshToken,
        Boolean allSessions
) {
    public boolean revokeAllSessions() {
        return Boolean.TRUE.equals(allSessions);
    }
}
