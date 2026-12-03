package com.njangi.engagement.audit.dto;

public record AuditIntegriteDto(
        boolean integre,
        long totalEntrees,
        String premierHash,
        String dernierHash,
        String anomalie
) {
}
