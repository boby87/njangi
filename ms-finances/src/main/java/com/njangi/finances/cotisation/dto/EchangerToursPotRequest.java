package com.njangi.finances.cotisation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@Schema(description = "Demande d'échange de tour de passage entre deux tours planifiés d'une session (F-06)")
public record EchangerToursPotRequest(
        @NotNull(message = "L'identifiant du premier tour est obligatoire")
        UUID potSessionIdA,

        @NotNull(message = "L'identifiant du second tour est obligatoire")
        UUID potSessionIdB,

        @Schema(description = "Motif de l'échange (ex. urgence familiale ou médicale)")
        String motif
) {
}
