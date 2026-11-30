package com.njangi.identite.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Confirmation de réinitialisation de mot de passe via code OTP reçu par email")
public record ReinitialiserMotDePasseRequest(
        @Schema(description = "Adresse email associée au compte Njangi", example = "jp.mbarga@njangi.cm")
        @NotBlank(message = "L'adresse email est obligatoire")
        @Email(message = "Format d'adresse email invalide")
        String email,

        @Schema(description = "Code OTP à 6 chiffres reçu par email", example = "482910")
        @NotBlank(message = "Le code OTP est obligatoire")
        @Size(min = 6, max = 6, message = "Le code OTP doit contenir exactement 6 chiffres")
        String codeOtp,

        @Schema(description = "Nouveau mot de passe (minimum 6 caractères)", example = "NouveauSecret123!")
        @NotBlank(message = "Le nouveau mot de passe est obligatoire")
        @Size(min = 6, message = "Le mot de passe doit contenir au moins 6 caractères")
        String nouveauMotDePasse
) {}
