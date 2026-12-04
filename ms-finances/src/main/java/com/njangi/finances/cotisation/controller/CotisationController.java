package com.njangi.finances.cotisation.controller;

import com.njangi.finances.common.ApiResponse;
import com.njangi.finances.cotisation.dto.ContribuerEvenementRequest;
import com.njangi.finances.cotisation.dto.CotisationDto;
import com.njangi.finances.cotisation.dto.CreateCotisationRequest;
import com.njangi.finances.cotisation.dto.GenererCotisationsReunionRequest;
import com.njangi.finances.cotisation.dto.MettreAJourPaiementCotisationRequest;
import com.njangi.finances.cotisation.service.CotisationService;
import com.njangi.finances.cotisation.service.GouvernanceMembresClient;
import com.njangi.finances.security.FinancesRbacService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cotisations")
@Tag(name = "Cotisations", description = "Gestion des cotisations individuelles, événementielles libres et des appels de fonds par réunion")
public class CotisationController {

    private final CotisationService cotisationService;
    private final GouvernanceMembresClient gouvernanceMembresClient;
    private final FinancesRbacService rbacService;

    @Autowired
    public CotisationController(CotisationService cotisationService,
                                GouvernanceMembresClient gouvernanceMembresClient,
                                FinancesRbacService rbacService) {
        this.cotisationService = cotisationService;
        this.gouvernanceMembresClient = gouvernanceMembresClient;
        this.rbacService = rbacService;
    }

    public CotisationController(CotisationService cotisationService) {
        this(cotisationService, null, null);
    }

    @PostMapping
    @Operation(summary = "Créer une cotisation individuelle manuellement")
    public ResponseEntity<ApiResponse<CotisationDto>> creerCotisation(
            @Valid @RequestBody CreateCotisationRequest request) {
        CotisationDto dto = cotisationService.creerCotisation(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dto, "Cotisation créée avec succès"));
    }

    @PostMapping("/reunion/generer")
    @Operation(summary = "Générer automatiquement les cotisations obligatoires pour une réunion")
    public ResponseEntity<ApiResponse<List<CotisationDto>>> genererCotisationsPourReunion(
            @Valid @RequestBody GenererCotisationsReunionRequest request) {
        List<CotisationDto> dtos = cotisationService.genererCotisationsPourReunion(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dtos, dtos.size() + " cotisations générées avec succès"));
    }

    @PostMapping("/reunion/{reunionId}/generer-auto")
    @Operation(summary = "Générer automatiquement les cotisations d'une réunion pour tous les membres actifs du groupe (F-08)")
    public ResponseEntity<ApiResponse<List<CotisationDto>>> genererAutoPourReunion(
            @PathVariable UUID reunionId,
            @RequestParam UUID groupeId,
            @RequestParam(required = false) LocalDate dateLimitePaiement,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        if (rbacService != null) {
            rbacService.verifierRole(groupeId, acteurId, "PRESIDENT", "TRESORIER", "SECRETAIRE", "CREATEUR");
        }
        List<UUID> membres = gouvernanceMembresClient != null
                ? gouvernanceMembresClient.listerMembresActifsIds(groupeId)
                : List.of();
        List<CotisationDto> dtos = cotisationService.genererCotisationsPourReunion(
                new GenererCotisationsReunionRequest(
                        groupeId,
                        reunionId,
                        membres,
                        dateLimitePaiement != null ? dateLimitePaiement : LocalDate.now().plusDays(7)
                )
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dtos, dtos.size() + " cotisations générées automatiquement pour la séance"));
    }

    @PostMapping("/evenementielle/contribuer")
    @Operation(summary = "Enregistrer une contribution volontaire à montant libre sur une collecte événementielle (F-12)")
    public ResponseEntity<ApiResponse<CotisationDto>> contribuerEvenementielle(
            @Valid @RequestBody ContribuerEvenementRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        CotisationDto dto = cotisationService.contribuerEvenementielle(request, acteurId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dto, "Contribution événementielle libre enregistrée avec succès"));
    }

    @PutMapping("/{id}/paiement")
    @Operation(summary = "Enregistrer un paiement (partiel ou total) sur une cotisation")
    public ResponseEntity<ApiResponse<CotisationDto>> enregistrerPaiement(
            @PathVariable UUID id,
            @Valid @RequestBody MettreAJourPaiementCotisationRequest request) {
        CotisationDto dto = cotisationService.enregistrerPaiement(id, request);
        return ResponseEntity.ok(ApiResponse.success(dto, "Paiement enregistré avec succès"));
    }

    @PutMapping("/{id}/retard")
    @Operation(summary = "Marquer une cotisation en retard (applique automatiquement la pénalité si tarif configuré)")
    public ResponseEntity<ApiResponse<CotisationDto>> marquerEnRetard(@PathVariable UUID id) {
        CotisationDto dto = cotisationService.marquerEnRetard(id);
        return ResponseEntity.ok(ApiResponse.success(dto, "Cotisation marquée en retard"));
    }

    @GetMapping("/en-retard")
    @Operation(summary = "Lister les cotisations impayées en retard depuis N jours (rappels automatiques J+2)")
    public ResponseEntity<ApiResponse<List<CotisationDto>>> listerEnRetard(
            @RequestParam(value = "jours", defaultValue = "2") int jours) {
        return ResponseEntity.ok(ApiResponse.success(cotisationService.listerEnRetardDepuisJours(jours)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtenir une cotisation par ID")
    public ResponseEntity<ApiResponse<CotisationDto>> obtenirParId(@PathVariable UUID id) {
        CotisationDto dto = cotisationService.obtenirParId(id);
        return ResponseEntity.ok(ApiResponse.success(dto));
    }

    @GetMapping("/reunion/{reunionId}")
    @Operation(summary = "Lister les cotisations d'une réunion")
    public ResponseEntity<ApiResponse<List<CotisationDto>>> obtenirCotisationsParReunion(
            @PathVariable UUID reunionId) {
        List<CotisationDto> dtos = cotisationService.obtenirCotisationsParReunion(reunionId);
        return ResponseEntity.ok(ApiResponse.success(dtos));
    }

    @GetMapping("/membre/{membreId}")
    @Operation(summary = "Lister les cotisations d'un membre")
    public ResponseEntity<ApiResponse<List<CotisationDto>>> obtenirCotisationsParMembre(
            @PathVariable UUID membreId) {
        List<CotisationDto> dtos = cotisationService.obtenirCotisationsParMembre(membreId);
        return ResponseEntity.ok(ApiResponse.success(dtos));
    }

    @GetMapping("/groupe/{groupeId}")
    @Operation(summary = "Lister les cotisations d'un groupe")
    public ResponseEntity<ApiResponse<List<CotisationDto>>> obtenirCotisationsParGroupe(
            @PathVariable UUID groupeId) {
        List<CotisationDto> dtos = cotisationService.obtenirCotisationsParGroupe(groupeId);
        return ResponseEntity.ok(ApiResponse.success(dtos));
    }
}
