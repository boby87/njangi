package com.njangi.finances.paiement.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record InitierPaiementCarteRequest(
        @NotNull(message = "L'identifiant de la cotisation est obligatoire")
        UUID cotisationId,

        @NotNull(message = "L'identifiant du membre est obligatoire")
        UUID membreId,

        @NotNull(message = "L'identifiant du groupe est obligatoire")
        UUID groupeId,

        @NotNull(message = "Le montant en XAF est obligatoire")
        @DecimalMin(value = "500", message = "Le montant minimum pour un paiement carte est de 500 XAF")
        BigDecimal montantXaf,

        @NotBlank(message = "La devise d'origine est obligatoire (EUR, USD, GBP, CAD)")
        @Size(min = 3, max = 3)
        String devise,

        @NotBlank(message = "La clé d'idempotence est obligatoire")
        @Size(max = 150)
        String cleIdempotence,

        String emailPayeur,
        String successUrl,
        String cancelUrl,
        String commentaire
) {
}
