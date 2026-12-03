package com.njangi.finances.cotisation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Contribution volontaire à une cotisation événementielle à montant libre (mariage, deuil, maladie — F-12)")
public record ContribuerEvenementRequest(
        @NotNull(message = "L'ID du groupe est obligatoire")
        UUID groupeId,

        @NotNull(message = "Le type de cotisation événementielle est obligatoire")
        UUID typeCotisationId,

        UUID membreId,

        UUID reunionId,

        @NotNull(message = "Le montant libre est obligatoire")
        @DecimalMin(value = "1", message = "La contribution doit être supérieure à 0 XAF")
        BigDecimal montantLibre
) {
}
