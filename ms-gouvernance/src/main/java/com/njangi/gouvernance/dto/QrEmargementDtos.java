package com.njangi.gouvernance.dto;

import jakarta.validation.constraints.NotBlank;

import java.time.LocalDateTime;
import java.util.UUID;

public final class QrEmargementDtos {

    private QrEmargementDtos() {
    }

    public record QrEmargementTokenDto(
            UUID reunionId,
            String token,
            LocalDateTime expireLe,
            String urlRelative
    ) {
    }

    public record ValiderQrEmargementRequest(
            @NotBlank(message = "Le jeton QR d'émargement est obligatoire")
            String token
    ) {
    }
}
