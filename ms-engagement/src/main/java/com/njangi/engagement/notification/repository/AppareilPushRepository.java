package com.njangi.engagement.notification.repository;

import com.njangi.engagement.notification.entity.AppareilPush;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppareilPushRepository extends JpaRepository<AppareilPush, UUID> {

    List<AppareilPush> findByUtilisateurIdAndActifTrueOrderByDernierUsageLeDesc(UUID utilisateurId);

    Optional<AppareilPush> findByUtilisateurIdAndTokenFcm(UUID utilisateurId, String tokenFcm);
}
