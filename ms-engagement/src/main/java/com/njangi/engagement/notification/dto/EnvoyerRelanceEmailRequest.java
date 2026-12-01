package com.njangi.engagement.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@Schema(description = "Demande d'envoi d'une relance ou convocation par Email + Notification In-App (F-17)")
public record EnvoyerRelanceEmailRequest(
        @NotNull(message = "L'identifiant du destinataire est obligatoire")
        UUID destinataireId,

        UUID groupeId,

        @Email(message = "Format d'adresse email invalide")
        String email,

        @NotBlank(message = "Le sujet est obligatoire")
        String sujet,

        @NotBlank(message = "Le message est obligatoire")
        String message,

        String typeObjet,

        String referenceObjet
) {}
