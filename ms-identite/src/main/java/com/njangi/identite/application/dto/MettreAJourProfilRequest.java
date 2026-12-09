package com.njangi.identite.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MettreAJourProfilRequest(
        @NotBlank(message = "Le prénom est obligatoire")
        @Size(max = 100, message = "Le prénom ne doit pas dépasser 100 caractères")
        String prenom,

        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 100, message = "Le nom ne doit pas dépasser 100 caractères")
        String nom,

        @Size(max = 100, message = "La ville ne doit pas dépasser 100 caractères")
        String ville,

        @Size(max = 100, message = "Le pays ne doit pas dépasser 100 caractères")
        String pays,

        @Size(max = 500, message = "L'URL de photo ne doit pas dépasser 500 caractères")
        String photoUrl
) {
}
