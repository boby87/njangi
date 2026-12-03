package com.njangi.engagement.audit.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record AuditLogDto(
        UUID id,
        UUID eventId,
        String sourceService,
        String eventType,
        UUID groupeId,
        UUID acteurId,
        String entiteType,
        String entiteId,
        String resume,
        String payloadJson,
        String hashPrecedent,
        String hashEntree,
        LocalDateTime occurredAt,
        LocalDateTime createdAt
) {
}
