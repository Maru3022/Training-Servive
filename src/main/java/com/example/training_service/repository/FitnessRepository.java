package com.example.training_service.repository;

import com.example.training_service.model.Fitness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface FitnessRepository extends JpaRepository<Fitness, UUID> {

    Page<Fitness> findByCategory(String category, Pageable pageable);
}
