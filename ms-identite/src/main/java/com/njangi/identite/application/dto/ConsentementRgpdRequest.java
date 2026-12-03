package com.njangi.identite.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Enregistrement du consentement CGU et Politique de confidentialité RGPD (F-24)")
public record ConsentementRgpdRequest(
        @Schema(description = "Acceptation explicite des CGU et de la politique de confidentialité", example = "true")
        boolean cguAcceptees,

        @Schema(description = "Version acceptée", example = "2026.1")
        String versionCgu
) {
}
