package com.njangi.gouvernance.controller;

import com.njangi.gouvernance.dto.*;
import com.njangi.gouvernance.dto.QrEmargementDtos.QrEmargementTokenDto;
import com.njangi.gouvernance.dto.QrEmargementDtos.ValiderQrEmargementRequest;
import com.njangi.gouvernance.entity.RoleMembre;
import com.njangi.gouvernance.entity.StatutReunion;
import com.njangi.gouvernance.service.GroupeService;
import com.njangi.gouvernance.service.PresenceService;
import com.njangi.gouvernance.service.PvPdfService;
import com.njangi.gouvernance.service.QrEmargementService;
import com.njangi.gouvernance.service.RbacGouvernanceService;
import com.njangi.gouvernance.service.ReunionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reunions")
@Tag(name = "Réunions & Séances", description = "Gestion des réunions de tontine, ordre du jour, émargement des présences et procès-verbaux")
public class ReunionController {

    private final ReunionService reunionService;
    private final PresenceService presenceService;
    private final RbacGouvernanceService rbacService;
    private final GroupeService groupeService;
    private final PvPdfService pvPdfService;
    private final QrEmargementService qrEmargementService;

    public ReunionController(ReunionService reunionService,
                             PresenceService presenceService,
                             RbacGouvernanceService rbacService,
                             GroupeService groupeService,
                             PvPdfService pvPdfService,
                             QrEmargementService qrEmargementService) {
        this.reunionService = reunionService;
        this.presenceService = presenceService;
        this.rbacService = rbacService;
        this.groupeService = groupeService;
        this.pvPdfService = pvPdfService;
        this.qrEmargementService = qrEmargementService;
    }

    @GetMapping
    @Operation(summary = "Lister toutes les réunions")
    public ResponseEntity<ApiResponse<List<ReunionDto>>> findAll() {
        return ResponseEntity.ok(ApiResponse.ok(reunionService.findAll()));
    }

    @GetMapping("/a-venir")
    @Operation(summary = "Lister les réunions planifiées dans les N prochains jours (rappels automatiques J-3)")
    public ResponseEntity<ApiResponse<List<ReunionDto>>> findAVenir(
            @RequestParam(value = "jours", defaultValue = "3") int jours) {
        return ResponseEntity.ok(ApiResponse.ok(reunionService.findAVenirDansJours(jours)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter les détails d'une réunion par son identifiant")
    public ResponseEntity<ApiResponse<ReunionDto>> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(reunionService.findById(id)));
    }

    @GetMapping("/groupe/{groupeId}")
    @Operation(summary = "Lister les réunions d'un groupe ordonnées par date décroissante")
    public ResponseEntity<ApiResponse<List<ReunionDto>>> findByGroupe(@PathVariable UUID groupeId) {
        return ResponseEntity.ok(ApiResponse.ok(reunionService.findByGroupe(groupeId)));
    }

    @GetMapping("/groupe/{groupeId}/statut/{statut}")
    @Operation(summary = "Filtrer les réunions d'un groupe par statut")
    public ResponseEntity<ApiResponse<List<ReunionDto>>> findByGroupeAndStatut(
            @PathVariable UUID groupeId,
            @PathVariable StatutReunion statut) {
        return ResponseEntity.ok(ApiResponse.ok(reunionService.findByGroupeAndStatut(groupeId, statut)));
    }

    @PostMapping
    @Operation(summary = "Planifier une nouvelle réunion de tontine (Président / Secrétaire / Créateur)")
    public ResponseEntity<ApiResponse<ReunionDto>> create(
            @Valid @RequestBody CreateReunionRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRole(request.groupeId(), acteurId, RoleMembre.PRESIDENT, RoleMembre.SECRETAIRE, RoleMembre.CREATEUR);
        ReunionDto dto = reunionService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Réunion planifiée avec succès", dto));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier une réunion existante (Président / Secrétaire / Créateur)")
    public ResponseEntity<ApiResponse<ReunionDto>> update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateReunionRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRoleParReunion(id, acteurId, RoleMembre.PRESIDENT, RoleMembre.SECRETAIRE, RoleMembre.CREATEUR);
        return ResponseEntity.ok(ApiResponse.ok("Réunion mise à jour", reunionService.update(id, request)));
    }

    @PutMapping("/{id}/demarrer")
    @Operation(summary = "Démarrer la séance en direct (Président / Secrétaire / Créateur)")
    public ResponseEntity<ApiResponse<ReunionDto>> demarrer(
            @PathVariable UUID id,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRoleParReunion(id, acteurId, RoleMembre.PRESIDENT, RoleMembre.SECRETAIRE, RoleMembre.CREATEUR);
        return ResponseEntity.ok(ApiResponse.ok("Séance démarrée en direct", reunionService.demarrerReunion(id)));
    }

    @PutMapping("/{id}/cloturer")
    @Operation(summary = "Clôturer la séance et enregistrer le procès-verbal final (Président / Secrétaire / Créateur)")
    public ResponseEntity<ApiResponse<ReunionDto>> cloturer(
            @PathVariable UUID id,
            @RequestBody(required = false) CloturerReunionRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRoleParReunion(id, acteurId, RoleMembre.PRESIDENT, RoleMembre.SECRETAIRE, RoleMembre.CREATEUR);
        return ResponseEntity.ok(ApiResponse.ok("Réunion clôturée avec succès", reunionService.terminerReunion(id, request)));
    }

    @PutMapping("/{id}/annuler")
    @Operation(summary = "Annuler une réunion (Président / Créateur)")
    public ResponseEntity<ApiResponse<ReunionDto>> annuler(
            @PathVariable UUID id,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRoleParReunion(id, acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR);
        return ResponseEntity.ok(ApiResponse.ok("Réunion annulée", reunionService.annulerReunion(id)));
    }

    @PutMapping("/{id}/ordre-du-jour")
    @Operation(summary = "Mettre à jour l'ordre du jour officiel (Président / Secrétaire / Créateur)")
    public ResponseEntity<ApiResponse<ReunionDto>> updateOrdreJour(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateOrdreJourRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRoleParReunion(id, acteurId, RoleMembre.PRESIDENT, RoleMembre.SECRETAIRE, RoleMembre.CREATEUR);
        return ResponseEntity.ok(ApiResponse.ok("Ordre du jour mis à jour", reunionService.updateOrdreJour(id, request.ordreJour())));
    }

    @PutMapping("/{id}/compte-rendu")
    @Operation(summary = "Rédiger ou modifier le compte-rendu / PV (Secrétaire / Président / Créateur)")
    public ResponseEntity<ApiResponse<ReunionDto>> updateCompteRendu(
            @PathVariable UUID id,
            @RequestBody CloturerReunionRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRoleParReunion(id, acteurId, RoleMembre.SECRETAIRE, RoleMembre.PRESIDENT, RoleMembre.CREATEUR);
        return ResponseEntity.ok(ApiResponse.ok("Compte-rendu mis à jour", reunionService.updateCompteRendu(id, request.compteRendu())));
    }

    @GetMapping("/{id}/quorum")
    @Operation(summary = "Calculer le quorum et statistiques de présence de la séance")
    public ResponseEntity<ApiResponse<QuorumDto>> calculerQuorum(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(presenceService.calculerQuorum(id)));
    }

    @GetMapping(value = "/{id}/pv-pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Télécharger le Procès-Verbal (PV) officiel de la réunion au format PDF (F-13)")
    public ResponseEntity<byte[]> telechargerPvPdf(@PathVariable UUID id) {
        ReunionDto reunion = reunionService.findById(id);
        GroupeDto groupe = groupeService.findById(reunion.groupeId());
        QuorumDto quorum = presenceService.calculerQuorum(id);
        List<PresenceDto> presences = presenceService.getPresences(id);
        byte[] pdfBytes = pvPdfService.genererPvPdf(reunion, groupe, quorum, presences);
        String filename = "pv-njangi-" + id.toString().substring(0, 8) + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(pdfBytes);
    }

    @GetMapping("/{id}/presences")
    @Operation(summary = "Consulter le registre d'émargement des présences d'une réunion")
    public ResponseEntity<ApiResponse<List<PresenceDto>>> getPresences(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(presenceService.getPresences(id)));
    }

    @PostMapping("/{id}/presences")
    @Operation(summary = "Enregistrer la présence d'un membre individuel (Secrétaire / Président / Créateur)")
    public ResponseEntity<ApiResponse<PresenceDto>> enregistrerPresence(
            @PathVariable UUID id,
            @Valid @RequestBody EnregistrerPresenceRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRoleParReunion(id, acteurId, RoleMembre.SECRETAIRE, RoleMembre.PRESIDENT, RoleMembre.CREATEUR);
        PresenceDto dto = presenceService.enregistrerPresence(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Présence enregistrée", dto));
    }

    @PostMapping("/{id}/presences/batch")
    @Operation(summary = "Émarger l'appel complet des membres en une seule requête (Secrétaire / Président / Créateur)")
    public ResponseEntity<ApiResponse<List<PresenceDto>>> enregistrerPresencesBatch(
            @PathVariable UUID id,
            @Valid @RequestBody BatchPresencesRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRoleParReunion(id, acteurId, RoleMembre.SECRETAIRE, RoleMembre.PRESIDENT, RoleMembre.CREATEUR);
        List<PresenceDto> list = presenceService.enregistrerPresencesBatch(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Émargement par lot enregistré", list));
    }

    @PostMapping("/{id}/procuration")
    @Operation(summary = "Désigner un mandataire par procuration pour une séance (membre absent/diaspora ou bureau) (F-34)")
    public ResponseEntity<ApiResponse<PresenceDto>> declarerProcuration(
            @PathVariable UUID id,
            @Valid @RequestBody DeclarerProcurationRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        UUID membreCible = request.membreId() != null ? request.membreId() : acteurId;
        if (acteurId != null && membreCible != null && !acteurId.equals(membreCible)) {
            rbacService.verifierRoleParReunion(id, acteurId, RoleMembre.SECRETAIRE, RoleMembre.PRESIDENT, RoleMembre.CREATEUR);
        }
        PresenceDto dto = presenceService.declarerProcuration(id, membreCible, request);
        return ResponseEntity.ok(ApiResponse.ok("Procuration enregistrée avec succès", dto));
    }

    @DeleteMapping("/{id}/procuration")
    @Operation(summary = "Annuler une procuration enregistrée avant la clôture de la séance (F-34)")
    public ResponseEntity<ApiResponse<PresenceDto>> annulerProcuration(
            @PathVariable UUID id,
            @RequestParam(required = false) UUID membreId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        UUID cible = membreId != null ? membreId : acteurId;
        if (acteurId != null && cible != null && !acteurId.equals(cible)) {
            rbacService.verifierRoleParReunion(id, acteurId, RoleMembre.SECRETAIRE, RoleMembre.PRESIDENT, RoleMembre.CREATEUR);
        }
        PresenceDto dto = presenceService.annulerProcuration(id, cible);
        return ResponseEntity.ok(ApiResponse.ok("Procuration annulée", dto));
    }

    @PostMapping("/{id}/emargement-qr/token")
    @Operation(summary = "Générer un QR Code signé temporaire pour l'émargement express en salle (Président / Secrétaire / Créateur) (F-37)")
    public ResponseEntity<ApiResponse<QrEmargementTokenDto>> genererTokenQrEmargement(
            @PathVariable UUID id,
            @RequestParam(value = "dureeMinutes", required = false) Integer dureeMinutes,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        rbacService.verifierRoleParReunion(id, acteurId, RoleMembre.PRESIDENT, RoleMembre.SECRETAIRE, RoleMembre.CREATEUR);
        QrEmargementTokenDto dto = qrEmargementService.genererToken(id, dureeMinutes);
        return ResponseEntity.ok(ApiResponse.ok("QR Code d'émargement généré", dto));
    }

    @PostMapping("/{id}/emargement-qr/valider")
    @Operation(summary = "Valider sa présence PRESENT en scannant le QR Code signé de la séance (F-37)")
    public ResponseEntity<ApiResponse<PresenceDto>> validerQrEmargement(
            @PathVariable UUID id,
            @Valid @RequestBody ValiderQrEmargementRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        PresenceDto dto = qrEmargementService.validerEmargement(id, acteurId, request.token());
        return ResponseEntity.ok(ApiResponse.ok("Présence confirmée par QR Code !", dto));
    }
}
