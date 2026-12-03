package com.njangi.identite.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Réponse de confirmation d'envoi d'un code OTP 2FA")
public record Demande2FaResponse(
        @Schema(description = "Canal utilisé (EMAIL ou SMS)", example = "EMAIL")
        String canal,

        @Schema(description = "Destination masquée", example = "j***@njangi.cm")
        String destinationMasquee,

        @Schema(description = "Durée de validité en minutes", example = "5")
        int expireDansMinutes
) {
}
