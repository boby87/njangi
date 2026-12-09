package com.njangi.gouvernance.dto;

import com.njangi.gouvernance.entity.StatutGroupe;
import com.njangi.gouvernance.entity.TypeSiege;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record GroupeDto(
        UUID id,
        String nom,
        String description,
        UUID createurMembreId,
        TypeSiege typeSiege,
        String adresseSiege,
        BigDecimal montantCotisationPrincipale,
        String frequenceReunion,
        Integer nombreMembresMax,
        String codeInvitation,
        String reglementInterieur,
        StatutGroupe statut,
        boolean approbationManuelle,
        String logoUrl,
        String statutsTexte,
        String statutsPdfUrl,
        String reglementPdfUrl,
        String slug,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public GroupeDto(
            UUID id, String nom, String description, UUID createurMembreId,
            TypeSiege typeSiege, String adresseSiege, BigDecimal montantCotisationPrincipale,
            String frequenceReunion, Integer nombreMembresMax, String codeInvitation,
            String reglementInterieur, StatutGroupe statut, LocalDateTime createdAt, LocalDateTime updatedAt
    ) {
        this(id, nom, description, createurMembreId, typeSiege, adresseSiege,
                montantCotisationPrincipale, frequenceReunion, nombreMembresMax,
                codeInvitation, reglementInterieur, statut, false, null, null, null, null, null, createdAt, updatedAt);
    }

    public GroupeDto(
            UUID id, String nom, String description, UUID createurMembreId,
            TypeSiege typeSiege, String adresseSiege, BigDecimal montantCotisationPrincipale,
            String frequenceReunion, Integer nombreMembresMax, String codeInvitation,
            String reglementInterieur, StatutGroupe statut, boolean approbationManuelle,
            String logoUrl, LocalDateTime createdAt, LocalDateTime updatedAt
    ) {
        this(id, nom, description, createurMembreId, typeSiege, adresseSiege,
                montantCotisationPrincipale, frequenceReunion, nombreMembresMax,
                codeInvitation, reglementInterieur, statut, approbationManuelle, logoUrl,
                null, null, null, null, createdAt, updatedAt);
    }
}
