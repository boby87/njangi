package com.njangi.engagement.saas.controller;

import com.njangi.engagement.common.ApiResponse;
import com.njangi.engagement.saas.dto.SaasDtos.*;
import com.njangi.engagement.saas.service.SaasPlatformService;
import com.njangi.engagement.security.EngagementRbacService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/statistiques/saas")
@Tag(name = "Monétisation SaaS & Super-Admin", description = "Gestion des forfaits par tontine, facturation SaaS et Console Super-Admin Plateforme (F-35)")
public class SaasPlatformController {

    private final SaasPlatformService saasService;
    private final EngagementRbacService rbacService;

    public SaasPlatformController(
            SaasPlatformService saasService,
            EngagementRbacService rbacService
    ) {
        this.saasService = saasService;
        this.rbacService = rbacService;
    }

    @GetMapping("/plans")
    @Operation(summary = "Consulter le catalogue officiel des forfaits SaaS Njangi (Gratuit, Pro, Fédération)")
    public ResponseEntity<ApiResponse<List<PlanSaasDto>>> listerPlans() {
        return ResponseEntity.ok(ApiResponse.success(saasService.listerPlans()));
    }

    @GetMapping("/groupe/{groupeId}")
    @Operation(summary = "Consulter l'abonnement actif et les factures SaaS d'une tontine")
    public ResponseEntity<ApiResponse<EtatAbonnementGroupeResponse>> obtenirAbonnementGroupe(
            @PathVariable UUID groupeId,
            @RequestParam(required = false) String groupeNom
    ) {
        return ResponseEntity.ok(ApiResponse.success(saasService.obtenirAbonnementGroupe(groupeId, groupeNom)));
    }

    @GetMapping("/groupe/{groupeId}/droits")
    @Operation(summary = "Consulter les quotas et droits SaaS effectifs d'une tontine (application serveur F-35b)")
    public ResponseEntity<ApiResponse<DroitsForfaitDto>> obtenirDroitsForfait(
            @PathVariable UUID groupeId
    ) {
        return ResponseEntity.ok(ApiResponse.success(saasService.obtenirDroitsForfait(groupeId)));
    }

    @PostMapping("/groupe/{groupeId}/souscrire")
    @Operation(summary = "Souscrire ou changer le forfait SaaS d'une tontine (Président / Trésorier / Créateur ou Super-Admin)")
    public ResponseEntity<ApiResponse<EtatAbonnementGroupeResponse>> souscrireForfait(
            @PathVariable UUID groupeId,
            @Valid @RequestBody SouscrireForfaitRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @RequestHeader(value = "X-User-Email", required = false) String acteurEmail
    ) {
        rbacService.verifierRoleDansGroupe(
                groupeId, acteurId, acteurEmail,
                "PRESIDENT", "TRESORIER", "CREATEUR"
        );
        EtatAbonnementGroupeResponse res = saasService.souscrireForfait(groupeId, request, acteurId);
        String msg = request.essaiGratuit()
                ? "Essai gratuit de 14 jours activé avec succès !"
                : "Demande d'abonnement enregistrée. Votre facture est prête.";
        return ResponseEntity.ok(ApiResponse.success(res, msg));
    }

    @GetMapping("/super-admin/statut")
    @Operation(summary = "Vérifier si l'utilisateur connecté dispose des privilèges Super-Admin Plateforme")
    public ResponseEntity<ApiResponse<SuperAdminStatutDto>> statutSuperAdmin(
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        boolean isSuperAdmin = saasService.estSuperAdmin(userEmail);
        return ResponseEntity.ok(ApiResponse.success(new SuperAdminStatutDto(isSuperAdmin, userEmail)));
    }

    @GetMapping("/super-admin/vue-globale")
    @Operation(summary = "Consulter la vue globale Plateforme (KPIs SaaS, MRR, toutes les tontines, factures et santé microservices)")
    public ResponseEntity<ApiResponse<SuperAdminVueGlobaleDto>> vueGlobaleSuperAdmin(
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        return ResponseEntity.ok(ApiResponse.success(saasService.obtenirVueGlobaleSuperAdmin(userEmail)));
    }

    @PutMapping("/super-admin/groupe/{groupeId}/abonnement")
    @Operation(summary = "Activer, modifier, prolonger ou suspendre l'abonnement d'une tontine (Super-Admin uniquement)")
    public ResponseEntity<ApiResponse<AbonnementGroupeDto>> modifierAbonnementAdmin(
            @PathVariable UUID groupeId,
            @Valid @RequestBody ModifierAbonnementAdminRequest request,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId
    ) {
        AbonnementGroupeDto updated = saasService.modifierAbonnementParAdmin(groupeId, request, userEmail, acteurId);
        return ResponseEntity.ok(ApiResponse.success(updated, "Abonnement de la tontine mis à jour par le Super-Admin."));
    }

    @PutMapping("/super-admin/factures/{factureId}/valider")
    @Operation(summary = "Valider ou annuler une facture SaaS et activer immédiatement le forfait payé (Super-Admin uniquement)")
    public ResponseEntity<ApiResponse<FactureSaasDto>> validerFactureAdmin(
            @PathVariable UUID factureId,
            @RequestBody ValiderFactureAdminRequest request,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId
    ) {
        FactureSaasDto updated = saasService.validerFactureParAdmin(factureId, request, userEmail, acteurId);
        String msg = request.approuvee()
                ? "Facture validée : le forfait SaaS de la tontine est maintenant actif."
                : "Facture annulée.";
        return ResponseEntity.ok(ApiResponse.success(updated, msg));
    }
}
