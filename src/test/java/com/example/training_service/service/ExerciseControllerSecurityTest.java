package com.example.training_service.service;

import com.example.training_service.controller.ExerciseController;
import com.example.training_service.dto.ExerciseDTO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(value = ExerciseController.class, properties = "internal.gateway.secret=test-gateway-secret")
@ActiveProfiles("test")
class ExerciseControllerSecurityTest {

    private static final String INTERNAL_GATEWAY_SECRET = "test-gateway-secret";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ExerciseService exerciseService;

    private static final String VALID_EXERCISE = """
            {
              "name": "Bench Press",
              "description": "Chest exercise",
              "muscleGroup": "CHEST"
            }
            """;

    @Test
    void catalogMutationsRejectRequestsWithoutRole() throws Exception {
        mockMvc.perform(post("/api/v1/exercises")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_EXERCISE))
                .andExpect(status().isForbidden());

        verifyNoInteractions(exerciseService);
    }

    @Test
    void rejectsForgedAdminRoleWithoutGatewaySecret() throws Exception {
        mockMvc.perform(post("/api/v1/exercises")
                        .header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_EXERCISE))
                .andExpect(status().isForbidden());

        verifyNoInteractions(exerciseService);
    }

    @Test
    void catalogMutationsRejectNonAdminRoles() throws Exception {
        UUID exerciseId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/exercises")
                        .header("X-User-Role", "ATHLETE")
                        .header("X-Internal-Gateway-Secret", INTERNAL_GATEWAY_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_EXERCISE))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/exercises/{id}", exerciseId)
                        .header("X-User-Role", "COACH")
                        .header("X-Internal-Gateway-Secret", INTERNAL_GATEWAY_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_EXERCISE))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/exercises/{id}", exerciseId)
                        .header("X-User-Role", "ATHLETE")
                        .header("X-Internal-Gateway-Secret", INTERNAL_GATEWAY_SECRET))
                .andExpect(status().isForbidden());

        verifyNoInteractions(exerciseService);
    }

    @Test
    void administratorCanCreateExercise() throws Exception {
        when(exerciseService.create(any(ExerciseDTO.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(post("/api/v1/exercises")
                        .header("X-User-Role", "ADMIN")
                        .header("X-Internal-Gateway-Secret", INTERNAL_GATEWAY_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_EXERCISE))
                .andExpect(status().isCreated());

        verify(exerciseService).create(any(ExerciseDTO.class));
    }
}
