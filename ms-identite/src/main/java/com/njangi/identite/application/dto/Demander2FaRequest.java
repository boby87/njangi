package com.njangi.identite.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Requête de demande d'un code OTP 2FA pour opération financière sensible")
public record Demander2FaRequest(
        @Schema(description = "Motif de l'opération sensible", example = "DECAISSEMENT_POT")
        String motif,

        @Schema(description = "Canal souhaité (EMAIL ou SMS, optionnel)", example = "EMAIL")
        String canal
) {
}
