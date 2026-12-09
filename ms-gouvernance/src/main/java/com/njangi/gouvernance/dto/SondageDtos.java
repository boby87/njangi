package com.njangi.gouvernance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public final class SondageDtos {

    private SondageDtos() {
    }

    public record CreerSondageRequest(
            @NotBlank(message = "La question du sondage est obligatoire")
            @Size(max = 200)
            String titre,
            @Size(max = 1000)
            String description,
            @NotEmpty(message = "Au moins deux choix sont requis")
            List<String> options,
            String creeParNom,
            LocalDate dateEcheance
    ) {
        public CreerSondageRequest {
            options = options != null ? List.copyOf(options) : List.of();
        }
    }

    public record VoterSondageRequest(
            int optionIndex,
            UUID membreId,
            @NotBlank(message = "Le nom du votant est obligatoire")
            @Size(max = 160)
            String membreNom
    ) {
    }

    public record OptionResultatDto(
            int index,
            String libelle,
            int nombreVotes,
            int pourcentage
    ) {
    }

    public record SondageDto(
            UUID id,
            UUID groupeId,
            String titre,
            String description,
            String statut,
            String creeParNom,
            LocalDate dateEcheance,
            LocalDateTime createdAt,
            LocalDateTime clotureLe,
            int totalVotes,
            Integer monChoixIndex,
            List<OptionResultatDto> options
    ) {
        public SondageDto {
            options = options != null ? List.copyOf(options) : List.of();
        }
    }
}
