package com.njangi.gouvernance.repository;

import com.njangi.gouvernance.entity.VoteSondage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface VoteSondageRepository extends JpaRepository<VoteSondage, UUID> {
    List<VoteSondage> findBySondageIdOrderByDateVoteAsc(UUID sondageId);
    boolean existsBySondageIdAndMembreId(UUID sondageId, UUID membreId);
}
