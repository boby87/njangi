package com.njangi.finances.secours.repository;

import com.njangi.finances.secours.entity.AideSecours;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface AideSecoursRepository extends JpaRepository<AideSecours, UUID> {
    List<AideSecours> findByGroupeIdOrderByCreatedAtDesc(UUID groupeId);
}
