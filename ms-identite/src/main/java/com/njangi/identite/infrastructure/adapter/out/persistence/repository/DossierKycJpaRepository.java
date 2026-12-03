package com.njangi.identite.infrastructure.adapter.out.persistence.repository;

import com.njangi.identite.domain.model.StatutKyc;
import com.njangi.identite.infrastructure.adapter.out.persistence.entity.DossierKycJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DossierKycJpaRepository extends JpaRepository<DossierKycJpaEntity, UUID> {

    Optional<DossierKycJpaEntity> findFirstByUtilisateurIdOrderBySoumisLeDesc(UUID utilisateurId);

    List<DossierKycJpaEntity> findByStatutOrderBySoumisLeAsc(StatutKyc statut);
}
