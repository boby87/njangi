package com.njangi.finances.cotisation.dto;

import com.njangi.finances.cotisation.entity.CategorieCotisation;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record CreerTypeCotisationRequest(
        @NotNull(message = "L'ID du groupe est obligatoire")
        UUID groupeId,

        @NotBlank(message = "Le libellé est obligatoire")
        String libelle,

        String description,

        @NotNull(message = "La catégorie de cotisation est obligatoire")
        CategorieCotisation categorie,

        @NotNull(message = "Le montant est obligatoire")
        @DecimalMin(value = "0.0", inclusive = true, message = "Le montant ne peut pas être négatif")
        BigDecimal montant,

        boolean estRotatif,

        boolean estObligatoire,

        boolean estMontantLibre,

        String evenementMotif,

        LocalDate dateEvenement,

        BigDecimal montantMinimum
) {
    public CreerTypeCotisationRequest(
            UUID groupeId, String libelle, String description,
            CategorieCotisation categorie, BigDecimal montant,
            boolean estRotatif, boolean estObligatoire
    ) {
        this(groupeId, libelle, description, categorie, montant, estRotatif, estObligatoire,
                false, null, null, null);
    }
}
