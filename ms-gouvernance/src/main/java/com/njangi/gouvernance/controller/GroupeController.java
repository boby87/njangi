package com.njangi.gouvernance.controller;

import com.njangi.gouvernance.dto.*;
import com.njangi.gouvernance.entity.RoleMembre;
import com.njangi.gouvernance.entity.StatutMembreGroupe;
import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.service.BlasonStorageService;
import com.njangi.gouvernance.service.GroupeDocumentStorageService;
import com.njangi.gouvernance.service.GroupeService;
import com.njangi.gouvernance.service.RbacGouvernanceService;
import com.njangi.gouvernance.service.SaasQuotaGouvernanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/groupes")
@Tag(name = "Groupes de Tontine", description = "Gestion des tontines, sièges (fixe/rotatif), invitations et adhésions")
public class GroupeController {

    private final GroupeService groupeService;
    private final RbacGouvernanceService rbacService;
    private final BlasonStorageService blasonStorageService;
    private final GroupeDocumentStorageService documentStorageService;
    private final SaasQuotaGouvernanceService saasQuotaService;

    public GroupeController(
            GroupeService groupeService,
            RbacGouvernanceService rbacService,
            BlasonStorageService blasonStorageService,
            GroupeDocumentStorageService documentStorageService,
            SaasQuotaGouvernanceService saasQuotaService
    ) {
        this.groupeService = groupeService;
        this.rbacService = rbacService;
        this.blasonStorageService = blasonStorageService;
        this.documentStorageService = documentStorageService;
        this.saasQuotaService = saasQuotaService;
    }

    @GetMapping
    @Operation(summary = "Lister les tontines de l'utilisateur connecté (tous=true réservé aux appels internes)")
    public ResponseEntity<ApiResponse<List<GroupeDto>>> getAll(
            @RequestHeader(value = "X-User-Id", required = false) UUID userId,
            @RequestParam(value = "tous", defaultValue = "false") boolean tous) {
        // Un utilisateur authentifié via la Gateway ne voit que SES tontines (anti-énumération)
        if (userId != null) {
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
    @Operation(summary = "Ajouter manuellement un membre à une tontine (Président / Créateur / Secrétaire)")
    public ResponseEntity<ApiResponse<GroupeMembreDto>> ajouterMembre(
            @PathVariable UUID id,
            @Valid @RequestBody AjouterMembreRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRole(id, acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR, RoleMembre.SECRETAIRE);
        long effectifActuel = groupeService.compterMembresActifs(id);
        saasQuotaService.verifierQuotaMembres(id, effectifActuel + 1);
        GroupeMembreDto dto = groupeService.ajouterMembre(id, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Membre ajouté avec succès", dto));
    }

    @PostMapping("/{id}/membres/import-batch")
    @Operation(summary = "Rattacher en lot des membres importés depuis Excel/CSV à une tontine (Président / Créateur / Secrétaire)")
    public ResponseEntity<ApiResponse<ImportMembresGroupeResponse>> importerMembresBatch(
            @PathVariable UUID id,
            @Valid @RequestBody ImportMembresGroupeRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRole(id, acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR, RoleMembre.SECRETAIRE);
        saasQuotaService.verifierFonctionnalite(id, "IMPORT_EXCEL", "Assistant d'Import Excel / CSV");
        long effectifActuel = groupeService.compterMembresActifs(id);
        long ajoutsEstimes = request.membres() != null ? request.membres().size() : 0L;
        saasQuotaService.verifierQuotaMembres(id, Math.max(effectifActuel, ajoutsEstimes));
        ImportMembresGroupeResponse bilan = groupeService.importerMembresBatch(id, request.membres());
        String msg = String.format(
                "%d membre(s) ajouté(s), %d mis à jour, %d déjà à jour.",
                bilan.ajoutes(), bilan.misAJour(), bilan.ignores()
        );
        return ResponseEntity.ok(ApiResponse.ok(msg, bilan));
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
        GroupeDto cible = groupeService.findByCodeInvitation(codeInvitation.trim());
        if (!cible.approbationManuelle()) {
            long effectifActuel = groupeService.compterMembresActifs(cible.id());
            saasQuotaService.verifierQuotaMembres(cible.id(), effectifActuel + 1);
        }
        GroupeMembreDto dto = groupeService.rejoindreParCode(codeInvitation.trim(), effectiveMembreId);
        String msg = dto.statut() == StatutMembreGroupe.EN_ATTENTE
                ? "Demande d'adhésion transmise au Président pour approbation."
                : "Vous avez rejoint la tontine avec succès";
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(msg, dto));
    }

    @GetMapping("/{id}/demandes-adhesion")
    @Operation(summary = "Lister les demandes d'adhésion en attente d'approbation (Président / Créateur / Secrétaire)")
    public ResponseEntity<ApiResponse<List<GroupeMembreDto>>> listerDemandesEnAttente(
            @PathVariable UUID id,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRole(id, acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR, RoleMembre.SECRETAIRE);
        return ResponseEntity.ok(ApiResponse.ok(groupeService.getDemandesEnAttente(id)));
    }

    @PutMapping("/{id}/membres/{membreId}/approbation")
    @Operation(summary = "Approuver ou refuser une demande d'adhésion en attente (Président / Créateur / Secrétaire)")
    public ResponseEntity<ApiResponse<GroupeMembreDto>> traiterDemandeAdhesion(
            @PathVariable UUID id,
            @PathVariable UUID membreId,
            @RequestBody ApprobationMembreRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRole(id, acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR, RoleMembre.SECRETAIRE);
        if (request.approuve()) {
            long effectifActuel = groupeService.compterMembresActifs(id);
            saasQuotaService.verifierQuotaMembres(id, effectifActuel + 1);
        }
        GroupeMembreDto dto = groupeService.traiterDemandeAdhesion(id, membreId, request.approuve());
        String msg = request.approuve() ? "Demande d'adhésion approuvée" : "Demande d'adhésion refusée";
        return ResponseEntity.ok(ApiResponse.ok(msg, dto));
    }

    @PostMapping(value = "/{id}/blason", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Téléverser le blason / photo personnalisée d'une tontine (JPEG/PNG/WebP max 2 Mo)")
    public ResponseEntity<ApiResponse<GroupeDto>> televerserBlason(
            @PathVariable UUID id,
            @RequestParam("fichier") MultipartFile fichier,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRole(id, acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR);
        try {
            String url = blasonStorageService.enregistrer(id, fichier.getBytes());
            GroupeDto updated = groupeService.mettreAJourLogoUrl(id, url + "?v=" + System.currentTimeMillis());
            return ResponseEntity.ok(ApiResponse.ok("Blason de la tontine mis à jour", updated));
        } catch (IOException e) {
            throw new BusinessException("Impossible de lire l'image envoyée : " + e.getMessage());
        }
    }

    @GetMapping("/{id}/blason")
    @Operation(summary = "Afficher le blason / photo personnalisée d'une tontine")
    public ResponseEntity<byte[]> obtenirBlason(@PathVariable UUID id) {
        BlasonStorageService.BlasonCharge blason = blasonStorageService.charger(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(blason.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(blason.contenu());
    }

    @PostMapping(value = "/{id}/documents/{type}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Téléverser les Statuts ou le Règlement intérieur au format PDF (max 5 Mo)")
    public ResponseEntity<ApiResponse<GroupeDto>> televerserDocumentPdf(
            @PathVariable UUID id,
            @PathVariable String type,
            @RequestParam("fichier") MultipartFile fichier,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRole(id, acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR, RoleMembre.SECRETAIRE);
        String cleanType = documentStorageService.normaliserType(type);
        try {
            String url = documentStorageService.enregistrerPdf(id, cleanType, fichier.getBytes());
            GroupeDto updated = groupeService.mettreAJourDocumentPdfUrl(id, cleanType, url + "?v=" + System.currentTimeMillis());
            String msg = GroupeDocumentStorageService.TYPE_STATUTS.equals(cleanType)
                    ? "Statuts (PDF) enregistrés avec succès"
                    : "Règlement intérieur (PDF) enregistré avec succès";
            return ResponseEntity.ok(ApiResponse.ok(msg, updated));
        } catch (IOException e) {
            throw new BusinessException("Impossible de lire le document PDF envoyé : " + e.getMessage());
        }
    }

    @GetMapping("/{id}/documents/{type}")
    @Operation(summary = "Consulter ou télécharger les Statuts ou le Règlement intérieur (PDF)")
    public ResponseEntity<byte[]> obtenirDocumentPdf(
            @PathVariable UUID id,
            @PathVariable String type) {
        GroupeDocumentStorageService.DocumentCharge doc = documentStorageService.chargerPdf(id, type);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + doc.nomFichier() + "\"")
                .cacheControl(CacheControl.noCache())
                .body(doc.contenu());
    }

    @PutMapping("/{id}/documents/texte")
    @Operation(summary = "Mettre à jour le texte des Statuts et/ou du Règlement intérieur (Président / Créateur / Secrétaire)")
    public ResponseEntity<ApiResponse<GroupeDto>> modifierDocumentsTexte(
            @PathVariable UUID id,
            @RequestBody ModifierDocumentsTexteRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRole(id, acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR, RoleMembre.SECRETAIRE);
        GroupeDto updated = groupeService.mettreAJourDocumentsTexte(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Statuts et règlement intérieur mis à jour", updated));
    }
}
