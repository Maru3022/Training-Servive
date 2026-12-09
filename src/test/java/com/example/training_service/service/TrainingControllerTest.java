package com.example.training_service.service;

import com.example.training_service.TrainingBulkLoader;
import com.example.training_service.controller.TrainingController;
import com.example.training_service.dto.SetDTO;
import com.example.training_service.dto.TrainingDTO;
import com.example.training_service.model.TrainingStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TrainingController.class)
@ActiveProfiles("test")
@TestPropertySource(properties = {
    "server.port=8085",
    "spring.datasource.url=jdbc:postgresql://localhost:44322/mydatabase",
    "spring.datasource.username=myuser",
    "spring.datasource.password=secret",
    "internal.gateway.secret=test-only-internal-gateway-secret",
    "spring.data.redis.host=localhost",
    "spring.data.redis.port=6379",
    "spring.kafka.bootstrap-servers=localhost:9092"
})
class TrainingControllerTest {

    private static final String BASE_URL = "/api/v1/trainings";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TrainingBulkLoader trainingBulkLoader;

    @MockitoBean
    private TrainingService trainingService;

    @Autowired
    private ObjectMapper objectMapper;

    private TrainingDTO defaultDto;
    private UUID trainingId;
    private UUID userId;

    @BeforeEach
    void setUp() {
        trainingId = UUID.randomUUID();
        userId = UUID.randomUUID();

        defaultDto = TrainingDTO.builder()
                .training_date(LocalDate.now())
                .user_id(userId)
                .training_name("Leg Day")
                .training_status(TrainingStatus.PLANNED)
                .sets(List.of())
                .build();
    }

    @Test
    void triggerBulkLoad_ShouldReturnOk() throws Exception {
        mockMvc.perform(
                        post(BASE_URL + "/bulk-load")
                                .header("X-User-Role", "ADMIN")
                                .header("X-Internal-Gateway-Secret", "test-only-internal-gateway-secret")
                                .param("count", "100")
                                .param("batchSize", "10")
                )
                .andExpect(status().isOk());

        verify(trainingBulkLoader, timeout(100)).runBulkLoad(100, 10);
    }

    @Test
    void postTrainings_ShouldReturnAccepted() throws Exception {
        when(trainingService.createTraining(any(TrainingDTO.class))).thenReturn(trainingId);

        mockMvc.perform(
                        post(BASE_URL)
                                .header("X-User-Id", userId.toString())
                                .header("X-Internal-Gateway-Secret", "test-only-internal-gateway-secret")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(defaultDto)))
                .andExpect(status().isAccepted())
                .andExpect(content().string(containsString(trainingId.toString())));
    }

    @Test
    void postTrainings_ShouldReturnBadRequest_WhenInvalidJson() throws Exception {
        mockMvc.perform(
                        post(BASE_URL)
                                .header("X-User-Id", userId.toString())
                                .header("X-Internal-Gateway-Secret", "test-only-internal-gateway-secret")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"invalid\": \"json\"}")
                )
                .andExpect(status().isBadRequest());
    }

    @Test
    void getTraining_ShouldReturnTraining() throws Exception {
        TrainingDTO trainingDTO = TrainingDTO.builder()
                .id(trainingId)
                .training_name("Morning Run")
                .training_date(LocalDate.now())
                .user_id(userId)
                .training_status(TrainingStatus.PLANNED)
                .sets(List.of())
                .build();

        when(trainingService.getTraining(trainingId)).thenReturn(trainingDTO);

        mockMvc.perform(
                        get(BASE_URL + "/{id}", trainingId)
                                .header("X-User-Id", userId.toString())
                                .header("X-Internal-Gateway-Secret", "test-only-internal-gateway-secret")
                                .header("X-User-Role", "USER"))
                                .header("X-Internal-Gateway-Secret", "test-only-internal-gateway-secret")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(trainingId.toString()))
                .andExpect(jsonPath("$.training_name").value("Morning Run"));
    }

    @Test
    void updateTraining_ShouldReturnOk() throws Exception {
        TrainingDTO requestDto = TrainingDTO.builder()
                .id(trainingId)
                .training_date(LocalDate.now())
                .user_id(userId)
                .training_name("Update Name")
                .training_status(TrainingStatus.PLANNED)
                .sets(List.of())
                .build();

        TrainingDTO responseDto = TrainingDTO.builder()
                .id(trainingId)
                .training_date(LocalDate.now())
                .user_id(userId)
                .training_name("Update Name")
                .training_status(TrainingStatus.PLANNED)
                .sets(List.of())
                .build();

        when(trainingService.updateFullTraining(eq(trainingId), any(TrainingDTO.class)))
                .thenReturn(responseDto);
        when(trainingService.getTraining(trainingId)).thenReturn(responseDto);

        mockMvc.perform(
                        put(BASE_URL + "/{id}", trainingId)
                                .header("X-User-Id", userId.toString())
                                .header("X-Internal-Gateway-Secret", "test-only-internal-gateway-secret")
                                .header("X-User-Role", "USER")
                                .header("X-Internal-Gateway-Secret", "test-only-internal-gateway-secret")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(requestDto))
                ).andExpect(status().isOk())
                .andExpect(jsonPath("$.training_name").value("Update Name"));
    }

    @Test
    void deleteTrainings_ShouldReturnNoContent() throws Exception {
        doNothing().when(trainingService).deleteTraining(trainingId);
        when(trainingService.getTraining(trainingId)).thenReturn(defaultDto);

        mockMvc.perform(
                delete(BASE_URL + "/{id}", trainingId)
                        .header("X-User-Id", userId.toString())
                                .header("X-Internal-Gateway-Secret", "test-only-internal-gateway-secret")
                        .header("X-User-Role", "USER")
                                .header("X-Internal-Gateway-Secret", "test-only-internal-gateway-secret")
        ).andExpect(status().isNoContent());

        verify(trainingService).deleteTraining(trainingId);
    }

    @Test
    void patchSet_ShouldReturnOk() throws Exception {
        UUID setId = UUID.randomUUID();
        UUID exerciseId = UUID.randomUUID();
        SetDTO setDTO = SetDTO.builder()
                .id(setId)
                .exercise_id(exerciseId)
                .weight(50)
                .reps(12)
                .order_(1)
                .build();

        SetDTO patchedSetDTO = SetDTO.builder()
                .id(setId)
                .exercise_id(exerciseId)
                .weight(50)
                .reps(12)
                .order_(1)
                .build();

        when(trainingService.patchSetPerformance(eq(setId), any(SetDTO.class)))
                .thenReturn(patchedSetDTO);
        when(trainingService.getSetOwnerId(setId)).thenReturn(userId);

        mockMvc.perform(
                        patch(BASE_URL + "/sets/{setId}", setId)
                                .header("X-User-Id", userId.toString())
                                .header("X-Internal-Gateway-Secret", "test-only-internal-gateway-secret")
                                .header("X-User-Role", "ATHLETE")
                                .header("X-Internal-Gateway-Secret", "test-only-internal-gateway-secret")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(setDTO))
                ).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(setId.toString()))
                .andExpect(jsonPath("$.weight").value(50));
    }

    @Test
    void deleteExercise_ShouldReturnNoContent() throws Exception {
        UUID exerciseId = UUID.randomUUID();
        doNothing().when(trainingService).deleteSpecificTraining(exerciseId);
        when(trainingService.getSetOwnerId(exerciseId)).thenReturn(userId);

        mockMvc.perform(
                delete(BASE_URL + "/exercises/{exerciseId}", exerciseId)
                        .header("X-User-Id", userId.toString())
                                .header("X-Internal-Gateway-Secret", "test-only-internal-gateway-secret")
                        .header("X-User-Role", "ATHLETE")
                                .header("X-Internal-Gateway-Secret", "test-only-internal-gateway-secret")
        ).andExpect(status().isNoContent());

        verify(trainingService).deleteSpecificTraining(exerciseId);
    }

    @Test
    void patchSet_ShouldForbidDifferentUser() throws Exception {
        UUID setId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID attackerId = UUID.randomUUID();
        SetDTO request = SetDTO.builder().weight(80).reps(5).build();

        when(trainingService.getSetOwnerId(setId)).thenReturn(ownerId);

        mockMvc.perform(patch(BASE_URL + "/sets/{setId}", setId)
                        .header("X-User-Id", attackerId.toString())
                        .header("X-User-Role", "ATHLETE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());

        verify(trainingService, never()).patchSetPerformance(any(), any());
    }

    @Test
    void deleteExercise_ShouldForbidDifferentUser() throws Exception {
        UUID setId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID attackerId = UUID.randomUUID();

        when(trainingService.getSetOwnerId(setId)).thenReturn(ownerId);

        mockMvc.perform(delete(BASE_URL + "/exercises/{exerciseId}", setId)
                        .header("X-User-Id", attackerId.toString())
                        .header("X-User-Role", "ATHLETE"))
                .andExpect(status().isForbidden());

        verify(trainingService, never()).deleteSpecificTraining(any());
    }
}
