package com.njangi.gouvernance.dto;

import com.njangi.gouvernance.entity.TypeMessageGroupe;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EnvoyerMessageRequest(
        @NotBlank(message = "Le contenu du message est obligatoire")
        @Size(max = 2000, message = "Le message ne peut pas dépasser 2000 caractères")
        String contenu,

        @Size(max = 200)
        String auteurNom,

        TypeMessageGroupe typeMessage,

        @Size(max = 1000)
        String pieceJointeUrl,

        @Size(max = 255)
        String pieceJointeNom,

        Boolean epingle
) {
}
