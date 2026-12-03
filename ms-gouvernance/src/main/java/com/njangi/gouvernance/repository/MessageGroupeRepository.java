package com.njangi.gouvernance.repository;

import com.njangi.gouvernance.entity.MessageGroupe;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface MessageGroupeRepository extends JpaRepository<MessageGroupe, UUID> {

    List<MessageGroupe> findTop100ByGroupeIdAndSupprimeFalseOrderByCreatedAtDesc(UUID groupeId);

    List<MessageGroupe> findByGroupeIdAndSupprimeFalseAndCreatedAtAfterOrderByCreatedAtAsc(
            UUID groupeId,
            LocalDateTime after
    );

    List<MessageGroupe> findByGroupeIdAndEstEpingleTrueAndSupprimeFalseOrderByCreatedAtDesc(UUID groupeId);
}
