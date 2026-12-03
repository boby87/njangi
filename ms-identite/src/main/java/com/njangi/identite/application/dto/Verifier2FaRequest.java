package com.njangi.identite.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

@Schema(description = "Requête de vérification d'un code OTP 2FA pour opération sensible")
public record Verifier2FaRequest(
        @Schema(description = "Identifiant de l'utilisateur (optionnel si fourni par JWT/X-User-Id)")
        UUID utilisateurId,

        @NotBlank(message = "Le code OTP 2FA à 6 chiffres est obligatoire")
        @Schema(description = "Code OTP à 6 chiffres", example = "482910")
        String codeOtp
) {
}
