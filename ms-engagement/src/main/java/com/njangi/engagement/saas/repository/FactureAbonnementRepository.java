package com.njangi.engagement.saas.repository;

import com.njangi.engagement.saas.entity.FactureAbonnement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface FactureAbonnementRepository extends JpaRepository<FactureAbonnement, UUID> {
    List<FactureAbonnement> findByGroupeIdOrderByDateEmissionDesc(UUID groupeId);
    List<FactureAbonnement> findTop100ByOrderByDateEmissionDesc();
}
