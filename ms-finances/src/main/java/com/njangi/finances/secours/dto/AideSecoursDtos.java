package com.njangi.finances.secours.dto;

import com.njangi.finances.secours.entity.StatutAideSecours;
import com.njangi.finances.secours.entity.TypeEvenementSecours;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public final class AideSecoursDtos {

    private AideSecoursDtos() {
    }

    public record DemanderAideSecoursRequest(
            @NotNull(message = "L'identifiant du groupe est obligatoire")
            UUID groupeId,
            UUID sessionId,
            @NotNull(message = "Le bénéficiaire est obligatoire")
            UUID beneficiaireId,
            @NotBlank(message = "Le nom du bénéficiaire est obligatoire")
            @Size(max = 160)
            String beneficiaireNom,
            @NotNull(message = "Le type d'événement est obligatoire")
            TypeEvenementSecours typeEvenement,
            @Size(max = 2000)
            String description,
            @NotNull(message = "Le montant demandé est obligatoire")
            @DecimalMin(value = "1000", message = "Le montant minimum est 1 000 XAF")
            BigDecimal montantDemandeXaf,
            LocalDate dateEvenement,
            @Size(max = 500)
            String justificatifUrl
    ) {}

    public record DeciderAideSecoursRequest(
            boolean approuvee,
            @DecimalMin(value = "1000", message = "Le montant accordé doit être >= 1 000 XAF")
            BigDecimal montantAccordeXaf,
            @Size(max = 1000)
            String motifDecision
    ) {}

    public record VerserAideSecoursRequest(
            @NotBlank(message = "Le mode de versement est obligatoire")
            String modeVersement,
            @Size(max = 120)
            String referenceVersement,
            @DecimalMin(value = "1000", message = "Le montant versé doit être >= 1 000 XAF")
            BigDecimal montantVerseXaf,
            @Size(max = 1000)
            String commentaire
    ) {}

    public record AideSecoursDto(
            UUID id,
            UUID groupeId,
            UUID sessionId,
            UUID beneficiaireId,
            String beneficiaireNom,
            TypeEvenementSecours typeEvenement,
            String typeEvenementLibelle,
            String description,
            BigDecimal montantDemandeXaf,
            BigDecimal montantAccordeXaf,
            StatutAideSecours statut,
            String justificatifUrl,
            String modeVersement,
            String referenceVersement,
            String motifDecision,
            LocalDate dateEvenement,
            LocalDateTime dateApprobation,
            LocalDateTime dateVersement,
            LocalDateTime createdAt
    ) {}

    public record BilanCaisseSecoursDto(
            UUID groupeId,
            BigDecimal totalCollecteSecoursXaf,
            BigDecimal totalAidesVerseesXaf,
            BigDecimal totalAidesEnAttenteXaf,
            BigDecimal soldeDisponibleSecoursXaf,
            int nombreDemandesEnAttente,
            int nombreAidesApprouvees,
            int nombreAidesVersees,
            List<AideSecoursDto> aides
    ) {
        public BilanCaisseSecoursDto {
            aides = aides == null ? List.of() : List.copyOf(aides);
        }
    }
}
