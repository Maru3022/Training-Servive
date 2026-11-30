package com.example.training_service.service;

import com.example.training_service.dto.FitnessDTO;
import com.example.training_service.exception.EntityNotFoundException;
import com.example.training_service.model.Fitness;
import com.example.training_service.repository.FitnessRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class FitnessService {

    private static final Logger log = LoggerFactory.getLogger(FitnessService.class);

    private final FitnessRepository fitnessRepository;

    public FitnessService(FitnessRepository fitnessRepository) {
        this.fitnessRepository = fitnessRepository;
    }

    @Transactional
    public FitnessDTO create(FitnessDTO dto) {
        Fitness fitness = Fitness.builder()
                .name(dto.getName())
                .description(dto.getDescription())
                .category(dto.getCategory())
                .durationMinutes(dto.getDurationMinutes())
                .build();
        return toDTO(fitnessRepository.save(fitness));
    }

    @Transactional(readOnly = true)
    public FitnessDTO getById(UUID id) {
        return toDTO(findOrThrow(id));
    }

    @Transactional(readOnly = true)
    public Page<FitnessDTO> getAll(Pageable pageable) {
        return fitnessRepository.findAll(pageable).map(this::toDTO);
    }

    @Transactional(readOnly = true)
    public Page<FitnessDTO> getByCategory(String category, Pageable pageable) {
        return fitnessRepository.findByCategory(category, pageable).map(this::toDTO);
    }

    @Transactional
    public FitnessDTO update(UUID id, FitnessDTO dto) {
        Fitness fitness = findOrThrow(id);
        fitness.setName(dto.getName());
        fitness.setDescription(dto.getDescription());
        fitness.setCategory(dto.getCategory());
        fitness.setDurationMinutes(dto.getDurationMinutes());
        return toDTO(fitnessRepository.save(fitness));
    }

    @Transactional
    public void delete(UUID id) {
        if (!fitnessRepository.existsById(id)) {
            throw new EntityNotFoundException("Fitness", id);
        }
        fitnessRepository.deleteById(id);
    }

    private Fitness findOrThrow(UUID id) {
        return fitnessRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Fitness", id));
    }

    public FitnessDTO toDTO(Fitness fitness) {
        return FitnessDTO.builder()
                .id(fitness.getId())
                .name(fitness.getName())
                .description(fitness.getDescription())
                .category(fitness.getCategory())
                .durationMinutes(fitness.getDurationMinutes())
                .createdAt(fitness.getCreatedAt())
                .updatedAt(fitness.getUpdatedAt())
                .build();
    }
}
