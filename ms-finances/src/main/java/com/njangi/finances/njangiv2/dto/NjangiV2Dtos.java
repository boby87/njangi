package com.njangi.finances.njangiv2.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public final class NjangiV2Dtos {

    private NjangiV2Dtos() {
    }

    // ---- F-27 : Parts multiples & Demi-parts ----
    public record DefinirPartMembreRequest(
            @NotNull(message = "L'identifiant du membre est obligatoire")
            UUID membreId,
            @NotBlank(message = "Le nom du membre est obligatoire")
            @Size(max = 160)
            String membreNom,
            UUID sessionId,
            @NotNull(message = "Le nombre de parts est obligatoire")
            @DecimalMin(value = "0.50", message = "Le nombre minimum est 0.5 part (demi-part)")
            @DecimalMax(value = "10.00", message = "Le nombre maximum est 10 parts")
            BigDecimal nombreParts,
            @Size(max = 160)
            String coTitulaireNom,
            @Size(max = 300)
            String observations
    ) {
    }

    public record PartMembreDto(
            UUID id,
            UUID groupeId,
            UUID sessionId,
            UUID membreId,
            String membreNom,
            BigDecimal nombreParts,
            String coTitulaireNom,
            String observations,
            LocalDateTime updatedAt
    ) {
    }

    // ---- F-26 : Prêts sur caisse & Cassation ----
    public record AccorderPretRequest(
            @NotNull(message = "L'identifiant du groupe est obligatoire")
            UUID groupeId,
            UUID sessionId,
            @NotNull(message = "L'emprunteur est obligatoire")
            UUID emprunteurId,
            @NotBlank(message = "Le nom de l'emprunteur est obligatoire")
            @Size(max = 160)
            String emprunteurNom,
            @Size(max = 160)
            String garantNom,
            @NotNull(message = "Le montant du prêt est obligatoire")
            @DecimalMin(value = "1000", message = "Le montant minimum d'un prêt est 1 000 XAF")
            BigDecimal montantPrincipalXaf,
            @NotNull(message = "Le taux d'intérêt mensuel est obligatoire")
            @DecimalMin(value = "0.00")
            @DecimalMax(value = "50.00")
            BigDecimal tauxInteretMensuel,
            int dureeMois,
            @Size(max = 300)
            String motif
    ) {
    }

    public record RembourserPretRequest(
            @NotNull(message = "Le montant remboursé est obligatoire")
            @DecimalMin(value = "100", message = "Le montant doit être supérieur ou égal à 100 XAF")
            BigDecimal montantXaf
    ) {
    }

    public record PretCaisseDto(
            UUID id,
            UUID groupeId,
            UUID sessionId,
            UUID emprunteurId,
            String emprunteurNom,
            String garantNom,
            BigDecimal montantPrincipalXaf,
            BigDecimal tauxInteretMensuel,
            int dureeMois,
            BigDecimal montantInteretsXaf,
            BigDecimal montantTotalDuXaf,
            BigDecimal montantRembourseXaf,
            BigDecimal resteAPayerXaf,
            String statut,
            LocalDate dateOctroi,
            LocalDate dateEcheance,
            LocalDate dateSolde,
            String motif
    ) {
    }

    public record QuotePartCassationDto(
            UUID membreId,
            String membreNom,
            BigDecimal nombreParts,
            BigDecimal pourcentageParts,
            BigDecimal beneficeAttribueXaf
    ) {
    }

    public record BilanCassationDto(
            UUID groupeId,
            BigDecimal totalPretsAccordesXaf,
            BigDecimal totalEncoursPretsXaf,
            BigDecimal totalInteretsPretsXaf,
            BigDecimal totalInteretsEncheresXaf,
            BigDecimal totalBeneficesDistribuablesXaf,
            BigDecimal totalPartsGroupe,
            List<QuotePartCassationDto> repartitionMembres
    ) {
        public BilanCassationDto {
            repartitionMembres = repartitionMembres != null ? List.copyOf(repartitionMembres) : List.of();
        }
    }

    // ---- F-28 : Enchères / Vente de la bouffe ----
    public record OuvrirEnchereRequest(
            @NotNull(message = "L'identifiant du groupe est obligatoire")
            UUID groupeId,
            UUID sessionId,
            UUID reunionId,
            @NotBlank(message = "Le libellé de la vente est obligatoire")
            @Size(max = 180)
            String libelle,
            @NotNull(message = "Le montant du pot est obligatoire")
            @DecimalMin(value = "1000")
            BigDecimal montantPotXaf,
            @DecimalMin(value = "0")
            BigDecimal miseMinimaleXaf
    ) {
    }

    public record PlacerOffreEnchereRequest(
            UUID membreId,
            @NotBlank(message = "Le nom de l'enchérisseur est obligatoire")
            @Size(max = 160)
            String membreNom,
            @NotNull(message = "Le montant de l'enchère est obligatoire")
            @DecimalMin(value = "100")
            BigDecimal montantOffreXaf
    ) {
    }

    public record OffreEnchereDto(
            UUID id,
            UUID enchereId,
            UUID membreId,
            String membreNom,
            BigDecimal montantOffreXaf,
            LocalDateTime dateOffre
    ) {
    }

    public record EncherePotDto(
            UUID id,
            UUID groupeId,
            UUID sessionId,
            UUID reunionId,
            String libelle,
            BigDecimal montantPotXaf,
            BigDecimal miseMinimaleXaf,
            BigDecimal meilleureOffreXaf,
            UUID meilleurEncherisseurId,
            String meilleurEncherisseurNom,
            BigDecimal montantNetGagnantXaf,
            String statut,
            LocalDateTime ouverteLe,
            LocalDateTime clotureeLe,
            List<OffreEnchereDto> offres
    ) {
        public EncherePotDto {
            offres = offres != null ? List.copyOf(offres) : List.of();
        }
    }
}
