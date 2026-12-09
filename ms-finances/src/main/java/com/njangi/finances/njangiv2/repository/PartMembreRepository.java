package com.njangi.finances.njangiv2.repository;

import com.njangi.finances.njangiv2.entity.PartMembre;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PartMembreRepository extends JpaRepository<PartMembre, UUID> {
    List<PartMembre> findByGroupeIdOrderByMembreNomAsc(UUID groupeId);
    Optional<PartMembre> findByGroupeIdAndMembreId(UUID groupeId, UUID membreId);
}
