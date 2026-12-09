package com.njangi.gouvernance.repository;

import com.njangi.gouvernance.entity.ActiviteGroupe;
import com.njangi.gouvernance.entity.VisibiliteActivite;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ActiviteGroupeRepository extends JpaRepository<ActiviteGroupe, UUID> {
    List<ActiviteGroupe> findByGroupeIdOrderByDateEvenementDescCreatedAtDesc(UUID groupeId);
    List<ActiviteGroupe> findByGroupeIdAndVisibiliteOrderByDateEvenementDescCreatedAtDesc(UUID groupeId, VisibiliteActivite visibilite);
}
