package com.njangi.gouvernance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public final class VitrineDtos {

    private VitrineDtos() {
    }

    public record CreerActiviteRequest(
            @NotBlank(message = "Le titre de l'activité est obligatoire")
            @Size(max = 200)
            String titre,
            @Size(max = 3000)
            String description,
            String categorie,
            LocalDate dateEvenement,
            @Size(max = 200)
            String lieu,
            String visibilite,
            @Size(max = 500)
            String videoExterneUrl,
            @Size(max = 160)
            String auteurNom
    ) {
    }

    public record MediaActiviteDto(
            UUID id,
            UUID activiteId,
            String typeMedia,
            String nomFichier,
            String contentType,
            long tailleOctets,
            String url,
            String legende,
            LocalDateTime createdAt
    ) {
    }

    public record ActiviteGroupeDto(
            UUID id,
            UUID groupeId,
            String titre,
            String description,
            String categorie,
            LocalDate dateEvenement,
            String lieu,
            String visibilite,
            String videoExterneUrl,
            String auteurNom,
            LocalDateTime createdAt,
            List<MediaActiviteDto> medias
    ) {
        public ActiviteGroupeDto {
            medias = medias != null ? List.copyOf(medias) : List.of();
        }
    }

    public record VitrineGroupeDto(
            UUID groupeId,
            String slug,
            String nom,
            String description,
            String logoUrl,
            String typeSiege,
            String frequenceReunion,
            String codeInvitation,
            long nombreMembresActifs,
            boolean estMembre,
            boolean peutPublier,
            List<ActiviteGroupeDto> activites
    ) {
        public VitrineGroupeDto {
            activites = activites != null ? List.copyOf(activites) : List.of();
        }
    }
}
