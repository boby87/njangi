package com.njangi.engagement.saas.dto;

import com.njangi.engagement.saas.entity.CodeForfait;
import com.njangi.engagement.saas.entity.CycleFacturation;
import com.njangi.engagement.saas.entity.StatutAbonnement;
import com.njangi.engagement.saas.entity.StatutFactureSaas;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public final class SaasDtos {

    private SaasDtos() {
    }

    public record PlanSaasDto(
            CodeForfait code,
            String libelle,
            String description,
            long prixMensuelXaf,
            long prixAnnuelXaf,
            long prixMensuelEur,
            long prixAnnuelEur,
            int limiteMembres,
            boolean populaire,
            List<String> fonctionnalites
    ) {
        public PlanSaasDto {
            fonctionnalites = fonctionnalites == null ? List.of() : List.copyOf(fonctionnalites);
        }
    }

    public record AbonnementGroupeDto(
            UUID id,
            UUID groupeId,
            String groupeNom,
            CodeForfait planCode,
            String planLibelle,
            CycleFacturation cycle,
            StatutAbonnement statut,
            BigDecimal prixXaf,
            int limiteMembres,
            LocalDateTime dateDebut,
            LocalDateTime dateFin,
            boolean autoRenouvellement,
            String referenceDerniereFacture,
            String notesAdmin
    ) {}

    public record DroitsForfaitDto(
            UUID groupeId,
            CodeForfait planCode,
            CodeForfait planEffectif,
            String planLibelle,
            StatutAbonnement statut,
            boolean actif,
            boolean estExpire,
            int limiteMembres,
            boolean accesNjangiV2,
            boolean accesVitrine,
            boolean accesImportExcel,
            boolean accesSondages,
            LocalDateTime dateFin
    ) {}

    public record FactureSaasDto(
            UUID id,
            UUID abonnementId,
            UUID groupeId,
            String groupeNom,
            CodeForfait planCode,
            CycleFacturation cycle,
            BigDecimal montantXaf,
            String modePaiement,
            StatutFactureSaas statut,
            String reference,
            String referenceExterne,
            LocalDateTime dateEmission,
            LocalDateTime datePaiement
    ) {}

    public record EtatAbonnementGroupeResponse(
            AbonnementGroupeDto abonnement,
            List<FactureSaasDto> factures,
            List<PlanSaasDto> plansDisponibles
    ) {
        public EtatAbonnementGroupeResponse {
            factures = factures == null ? List.of() : List.copyOf(factures);
            plansDisponibles = plansDisponibles == null ? List.of() : List.copyOf(plansDisponibles);
        }
    }

    public record SouscrireForfaitRequest(
            @NotNull(message = "Le forfait est obligatoire")
            CodeForfait planCode,
            CycleFacturation cycle,
            String modePaiement,
            String referenceExterne,
            String groupeNom,
            boolean essaiGratuit
    ) {}

    public record ModifierAbonnementAdminRequest(
            @NotNull(message = "Le forfait est obligatoire")
            CodeForfait planCode,
            CycleFacturation cycle,
            StatutAbonnement statut,
            Integer dureeJours,
            String groupeNom,
            String notesAdmin
    ) {}

    public record ValiderFactureAdminRequest(
            boolean approuvee,
            String notesAdmin
    ) {}

    public record SuperAdminStatutDto(
            boolean estSuperAdmin,
            String email
    ) {}

    public record TontineSuperAdminItem(
            UUID groupeId,
            String nom,
            String codeInvitation,
            String statutGroupe,
            int nombreMembresActuels,
            int nombreMembresMax,
            BigDecimal volumeCollecteXaf,
            AbonnementGroupeDto abonnement
    ) {}

    public record SanteServiceItem(
            String nom,
            boolean disponible,
            String detail
    ) {}

    public record SuperAdminVueGlobaleDto(
            int totalTontines,
            int tontinesPayantes,
            int tontinesEssai,
            int tontinesGratuites,
            int totalMembresPlateforme,
            BigDecimal mrrEstimeXaf,
            BigDecimal revenusEncaissesXaf,
            BigDecimal revenusEnAttenteXaf,
            int facturesEnAttenteCount,
            BigDecimal volumeTotalCotisationsXaf,
            long totalEntreesAudit,
            boolean auditIntegre,
            List<SanteServiceItem> santeServices,
            List<TontineSuperAdminItem> tontines,
            List<FactureSaasDto> factures
    ) {
        public SuperAdminVueGlobaleDto {
            santeServices = santeServices == null ? List.of() : List.copyOf(santeServices);
            tontines = tontines == null ? List.of() : List.copyOf(tontines);
            factures = factures == null ? List.of() : List.copyOf(factures);
        }
    }
}
