package com.njangi.gouvernance.repository;

import com.njangi.gouvernance.entity.SondageGroupe;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SondageGroupeRepository extends JpaRepository<SondageGroupe, UUID> {
    List<SondageGroupe> findByGroupeIdOrderByCreatedAtDesc(UUID groupeId);
}
