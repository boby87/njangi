package com.njangi.gouvernance.repository;

import com.njangi.gouvernance.entity.Groupe;
import com.njangi.gouvernance.entity.StatutGroupe;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface GroupeRepository extends JpaRepository<Groupe, UUID> {

    Optional<Groupe> findByCodeInvitation(String codeInvitation);

    Optional<Groupe> findBySlugIgnoreCase(String slug);

    boolean existsBySlugIgnoreCase(String slug);

    List<Groupe> findByCreateurMembreId(UUID createurMembreId);

    List<Groupe> findByStatut(StatutGroupe statut);

    boolean existsByCodeInvitation(String codeInvitation);
}
