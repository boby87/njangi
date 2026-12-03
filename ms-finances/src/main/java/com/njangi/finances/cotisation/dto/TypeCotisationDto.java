package com.njangi.finances.cotisation.dto;

import com.njangi.finances.cotisation.entity.CategorieCotisation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record TypeCotisationDto(
        UUID id,
        UUID groupeId,
        String libelle,
        String description,
        CategorieCotisation categorie,
        BigDecimal montant,
        boolean estRotatif,
        boolean estObligatoire,
        boolean estMontantLibre,
        String evenementMotif,
        LocalDate dateEvenement,
        BigDecimal montantMinimum,
        String statut,
        LocalDateTime createdAt
) {
}
