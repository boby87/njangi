package com.njangi.finances.njangiv2.repository;

import com.njangi.finances.njangiv2.entity.OffreEnchere;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OffreEnchereRepository extends JpaRepository<OffreEnchere, UUID> {
    List<OffreEnchere> findByEnchereIdOrderByMontantOffreXafDescDateOffreAsc(UUID enchereId);
}
