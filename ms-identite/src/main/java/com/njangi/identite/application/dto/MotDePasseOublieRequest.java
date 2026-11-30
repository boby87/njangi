package com.njangi.identite.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Demande de réinitialisation de mot de passe par code email")
public record MotDePasseOublieRequest(
        @Schema(description = "Adresse email associée au compte Njangi", example = "jp.mbarga@njangi.cm")
        @NotBlank(message = "L'adresse email est obligatoire")
        @Email(message = "Format d'adresse email invalide")
        String email
) {}
