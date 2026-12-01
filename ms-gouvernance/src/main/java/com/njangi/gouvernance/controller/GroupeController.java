package com.njangi.gouvernance.controller;

import com.njangi.gouvernance.dto.*;
import com.njangi.gouvernance.entity.RoleMembre;
import com.njangi.gouvernance.service.GroupeService;
import com.njangi.gouvernance.service.RbacGouvernanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/groupes")
@Tag(name = "Groupes de Tontine", description = "Gestion des tontines, sièges (fixe/rotatif), invitations et adhésions")
public class GroupeController {

    private final GroupeService groupeService;
    private final RbacGouvernanceService rbacService;

    public GroupeController(GroupeService groupeService, RbacGouvernanceService rbacService) {
        this.groupeService = groupeService;
        this.rbacService = rbacService;
    }

    @GetMapping
    @Operation(summary = "Lister les tontines de l'utilisateur connecté (ou toutes si tous=true)")
    public ResponseEntity<ApiResponse<List<GroupeDto>>> getAll(
            @RequestHeader(value = "X-User-Id", required = false) UUID userId,
            @RequestParam(value = "tous", defaultValue = "false") boolean tous) {
        if (userId != null && !tous) {
            return ResponseEntity.ok(ApiResponse.ok(groupeService.findByMembre(userId)));
        }
        return ResponseEntity.ok(ApiResponse.ok(groupeService.findAll()));
    }

    @GetMapping("/mes-groupes")
    @Operation(summary = "Lister uniquement les tontines dont l'utilisateur connecté est membre ou créateur")
    public ResponseEntity<ApiResponse<List<GroupeDto>>> getMesGroupes(
            @RequestHeader(value = "X-User-Id", required = false) UUID userId) {
        return ResponseEntity.ok(ApiResponse.ok(groupeService.findByMembre(userId)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter les informations d'un groupe par son ID")
    public ResponseEntity<ApiResponse<GroupeDto>> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(groupeService.findById(id)));
    }

    @GetMapping("/code/{code}")
    @Operation(summary = "Rechercher une tontine via son code d'invitation")
    public ResponseEntity<ApiResponse<GroupeDto>> getByCode(@PathVariable String code) {
        return ResponseEntity.ok(ApiResponse.ok(groupeService.findByCodeInvitation(code)));
    }

    @GetMapping("/createur/{createurId}")
    @Operation(summary = "Lister les tontines initiées par un créateur")
    public ResponseEntity<ApiResponse<List<GroupeDto>>> getByCreateur(@PathVariable UUID createurId) {
        return ResponseEntity.ok(ApiResponse.ok(groupeService.findByCreateur(createurId)));
    }

    @PostMapping
    @Operation(summary = "Créer un nouveau groupe de tontine (enregistre le créateur)")
    public ResponseEntity<ApiResponse<GroupeDto>> create(@Valid @RequestBody CreerGroupeRequest request) {
        GroupeDto dto = groupeService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Tontine créée avec succès", dto));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier les paramètres d'un groupe existant (Président / Créateur)")
    public ResponseEntity<ApiResponse<GroupeDto>> update(
            @PathVariable UUID id,
            @Valid @RequestBody ModifierGroupeRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRole(id, acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR);
        GroupeDto dto = groupeService.update(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Paramètres de la tontine mis à jour", dto));
    }

    @GetMapping("/{id}/membres")
    @Operation(summary = "Lister tous les membres adhérents à une tontine")
    public ResponseEntity<ApiResponse<List<GroupeMembreDto>>> getMembres(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(groupeService.getMembres(id)));
    }

    @GetMapping("/{id}/membres/{membreId}/role")
    @Operation(summary = "Consulter le rôle et le statut d'un membre dans une tontine (utilisé par le contrôle RBAC)")
    public ResponseEntity<ApiResponse<GroupeMembreDto>> getRoleMembre(
            @PathVariable UUID id,
            @PathVariable UUID membreId) {
        return ResponseEntity.ok(ApiResponse.ok(rbacService.obtenirRoleMembre(id, membreId)));
    }

    @PostMapping("/{id}/membres")
    @Operation(summary = "Ajouter manuellement un membre à une tontine")
    public ResponseEntity<ApiResponse<GroupeMembreDto>> ajouterMembre(
            @PathVariable UUID id,
            @Valid @RequestBody AjouterMembreRequest request) {
        GroupeMembreDto dto = groupeService.ajouterMembre(id, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Membre ajouté avec succès", dto));
    }

    @PutMapping("/{id}/membres/{membreId}/role")
    @Operation(summary = "Modifier le rôle d'un membre dans une tontine (Président / Créateur)")
    public ResponseEntity<ApiResponse<GroupeMembreDto>> modifierRoleMembre(
            @PathVariable UUID id,
            @PathVariable UUID membreId,
            @Valid @RequestBody ModifierRoleMembreRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        GroupeMembreDto dto = groupeService.modifierRoleMembre(id, membreId, request.role(), acteurId);
        return ResponseEntity.ok(ApiResponse.ok("Rôle du membre mis à jour avec succès", dto));
    }

    @DeleteMapping("/{id}/membres/{membreId}")
    @Operation(summary = "Retirer un membre d'une tontine (Président / Créateur)")
    public ResponseEntity<ApiResponse<Void>> retirerMembre(
            @PathVariable UUID id,
            @PathVariable UUID membreId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        groupeService.retirerMembre(id, membreId, acteurId);
        return ResponseEntity.ok(ApiResponse.ok("Membre retiré de la tontine", null));
    }

    @PostMapping("/rejoindre")
    @Operation(summary = "Rejoindre une tontine en saisissant un code d'invitation")
    public ResponseEntity<ApiResponse<GroupeMembreDto>> rejoindreParCode(
            @RequestParam String codeInvitation,
            @RequestParam(required = false) UUID membreId,
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId) {
        UUID effectiveMembreId = headerUserId != null ? headerUserId : membreId;
        if (effectiveMembreId == null) {
            throw new IllegalArgumentException("Identifiant membre manquant (X-User-Id ou membreId requis)");
        }
        GroupeMembreDto dto = groupeService.rejoindreParCode(codeInvitation.trim(), effectiveMembreId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Vous avez rejoint la tontine avec succès", dto));
    }
}
