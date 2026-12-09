package com.njangi.finances.njangiv2.repository;

import com.njangi.finances.njangiv2.entity.PretCaisse;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PretCaisseRepository extends JpaRepository<PretCaisse, UUID> {
    List<PretCaisse> findByGroupeIdOrderByCreatedAtDesc(UUID groupeId);
}
