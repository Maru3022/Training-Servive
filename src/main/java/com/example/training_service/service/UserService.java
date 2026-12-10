package com.example.training_service.service;

import com.example.training_service.dto.UserDTO;
import com.example.training_service.dto.auth.RegisterRequest;
import com.example.training_service.event.UserCreatedEvent;
import com.example.training_service.exception.DuplicateUserException;
import com.example.training_service.exception.EntityNotFoundException;
import com.example.training_service.model.User;
import com.example.training_service.outbox.OutboxEvent;
import com.example.training_service.outbox.OutboxEventRepository;
import com.example.training_service.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final Optional<RefreshTokenService> refreshTokenService;

    public UserService(UserRepository userRepository,
                       OutboxEventRepository outboxEventRepository,
                       ObjectMapper objectMapper) {
        this(userRepository, outboxEventRepository, objectMapper, Optional.empty());
    }

    @Autowired
    public UserService(UserRepository userRepository,
                       OutboxEventRepository outboxEventRepository,
                       ObjectMapper objectMapper,
                       Optional<RefreshTokenService> refreshTokenService) {
        this.userRepository = userRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
        this.refreshTokenService = refreshTokenService;
    }

    @Transactional
    public UserDTO createUser(UserDTO dto) {
        User user = User.builder()
                .username(dto.getUsername())
                .email(dto.getEmail())
                .fullName(dto.getFullName())
                .role(dto.getRole())
                .active(true)
                .build();
        User saved = userRepository.save(user);

        publishUserCreated(saved);

        return toDTO(saved);
    }

    @Transactional
    public User registerUser(RegisterRequest request, String passwordHash) {
        if (userRepository.existsByUsername(request.username())) {
            throw new DuplicateUserException("Username is already registered");
        }
        if (userRepository.existsByEmail(request.email())) {
            throw new DuplicateUserException("Email is already registered");
        }

        User saved = userRepository.save(User.builder()
                .username(request.username().trim())
                .email(request.email().trim().toLowerCase())
                .fullName(request.fullName().trim())
                .passwordHash(passwordHash)
                .role(com.example.training_service.model.Role.ATHLETE)
                .active(true)
                .build());
        publishUserCreated(saved);
        return saved;
    }

    private void publishUserCreated(User user) {
        try {
            UserCreatedEvent event = UserCreatedEvent.builder()
                    .eventId(UUID.randomUUID().toString())
                    .userId(user.getId().toString())
                    .username(user.getUsername())
                    .email(user.getEmail())
                    .fullName(user.getFullName())
                    .occurredAt(System.currentTimeMillis())
                    .build();

            OutboxEvent outboxEvent = new OutboxEvent();
            outboxEvent.setTopic("user.created");
            outboxEvent.setKey(user.getId().toString());
            outboxEvent.setPayload(objectMapper.writeValueAsString(event));
            outboxEventRepository.save(outboxEvent);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize UserCreatedEvent", e);
        }
    }

    @Cacheable(value = "users", key = "#id")
    @Transactional(readOnly = true)
    public UserDTO getById(UUID id) {
        return toDTO(findOrThrow(id));
    }

    @Transactional(readOnly = true)
    public Page<UserDTO> getAll(Pageable pageable) {
        return userRepository.findAll(pageable).map(this::toDTO);
    }

    @CacheEvict(value = "users", key = "#id")
    @Transactional
    public UserDTO update(UUID id, UserDTO dto) {
        User user = findOrThrow(id);
        user.setUsername(dto.getUsername());
        user.setEmail(dto.getEmail());
        user.setFullName(dto.getFullName());
        user.setDescription(dto.getDescription());
        user.setBirthDate(dto.getBirthDate());
        user.setRole(dto.getRole());
        return toDTO(userRepository.save(user));
    }

    @CacheEvict(value = "users", key = "#id")
    @Transactional
    public void softDelete(UUID id) {
        User user = findOrThrow(id);
        user.setActive(false);
        userRepository.save(user);
        refreshTokenService.ifPresent(service -> service.revokeAllForUser(id));
    }

    @CacheEvict(value = "users", key = "#id")
    @Transactional
    public void hardDelete(UUID id) {
        if (!userRepository.existsById(id)) {
            throw new EntityNotFoundException("User", id);
        }
        refreshTokenService.ifPresent(service -> service.revokeAllForUser(id));
        userRepository.deleteById(id);
    }

    @CacheEvict(value = "users", key = "#id")
    @Transactional
    public void updateAvatar(UUID id, byte[] data, String contentType) {
        User user = findOrThrow(id);
        user.setAvatarData(data);
        user.setAvatarContentType(contentType);
        userRepository.save(user);
    }

    @CacheEvict(value = "users", key = "#id")
    @Transactional
    public void deleteAvatar(UUID id) {
        updateAvatar(id, null, null);
    }

    @Transactional(readOnly = true)
    public User getEntity(UUID id) {
        return findOrThrow(id);
    }

    private User findOrThrow(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("User", id));
    }

    public UserDTO toDTO(User user) {
        return UserDTO.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .description(user.getDescription())
                .birthDate(user.getBirthDate())
                .hasAvatar(user.getAvatarData() != null && user.getAvatarData().length > 0)
                .role(user.getRole())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .active(user.isActive())
                .build();
    }
}
