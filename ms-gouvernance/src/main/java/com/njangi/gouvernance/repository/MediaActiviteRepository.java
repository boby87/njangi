package com.njangi.gouvernance.repository;

import com.njangi.gouvernance.entity.MediaActivite;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MediaActiviteRepository extends JpaRepository<MediaActivite, UUID> {
    List<MediaActivite> findByActiviteIdOrderByCreatedAtAsc(UUID activiteId);
}
