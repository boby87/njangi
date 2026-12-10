package com.njangi.finances.cotisation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ImportRepriseDtos {

    private ImportRepriseDtos() {
    }

    public record ImportPartItem(
            @NotNull UUID membreId,
            String membreNom,
            @NotNull BigDecimal nombreParts,
            String coTitulaireNom,
            String observations
    ) {}

    public record ImportPaiementItem(
            @NotNull UUID membreId,
            String caisse,
            @NotNull @DecimalMin(value = "100", message = "Le montant doit être >= 100 XAF")
            BigDecimal montantXaf,
            String modePaiement,
            LocalDate datePaiement,
            String reference,
            String statut,
            String commentaire
    ) {}

    public record ImportPretItem(
            @NotNull UUID emprunteurId,
            String emprunteurNom,
            @NotNull @DecimalMin(value = "1000", message = "Le principal du prêt doit être >= 1 000 XAF")
            BigDecimal montantPrincipalXaf,
            BigDecimal tauxInteretMensuel,
            Integer dureeMois,
            BigDecimal montantDejaRembourseXaf,
            String garantNom,
            String motif
    ) {}

    public record ImportRepriseRequest(
            UUID sessionId,
            UUID reunionId,
            List<@Valid ImportPartItem> parts,
            List<@Valid ImportPaiementItem> paiements,
            List<@Valid ImportPretItem> prets
    ) {
        public ImportRepriseRequest {
            parts = parts == null ? List.of() : List.copyOf(parts);
            paiements = paiements == null ? List.of() : List.copyOf(paiements);
            prets = prets == null ? List.of() : List.copyOf(prets);
        }
    }

    public record ImportRepriseResponse(
            int partsImportees,
            int paiementsImportes,
            int paiementsDoublonsIgnores,
            int pretsImportes,
            int pretsDoublonsIgnores,
            BigDecimal montantTotalReprisXaf,
            List<String> avertissements
    ) {
        public ImportRepriseResponse {
            avertissements = avertissements == null ? List.of() : List.copyOf(avertissements);
        }
    }
}
