package com.njangi.engagement.audit.repository;

import com.njangi.engagement.audit.entity.AuditLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    Optional<AuditLog> findTopByOrderByCreatedAtDescIdDesc();

    List<AuditLog> findByGroupeIdOrderByOccurredAtDesc(UUID groupeId, Pageable pageable);

    List<AuditLog> findByGroupeIdAndEventTypeOrderByOccurredAtDesc(UUID groupeId, String eventType, Pageable pageable);

    List<AuditLog> findAllByOrderByOccurredAtDesc(Pageable pageable);

    List<AuditLog> findAllByOrderByCreatedAtAscIdAsc();
}
