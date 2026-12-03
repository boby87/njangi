package com.njangi.identite.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Requête de renouvellement ou révocation de session par Refresh Token")
public record RefreshTokenRequest(
        @NotBlank(message = "Le refresh token est obligatoire")
        @Schema(description = "Jeton de rafraîchissement opaque émis lors de la connexion")
        String refreshToken
) {
}
