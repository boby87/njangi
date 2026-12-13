package com.njangi.gouvernance.controller;

import com.njangi.gouvernance.dto.ApiResponse;
import com.njangi.gouvernance.dto.SondageDtos.*;
import com.njangi.gouvernance.service.SaasQuotaGouvernanceService;
import com.njangi.gouvernance.service.SondageService;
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
@Tag(name = "Votes & Sondages", description = "Décisions collectives et votes en séance par groupe de tontine (F-29)")
public class SondageController {

    private final SondageService sondageService;
    private final SaasQuotaGouvernanceService saasQuotaService;

    public SondageController(
            SondageService sondageService,
            SaasQuotaGouvernanceService saasQuotaService
    ) {
        this.sondageService = sondageService;
        this.saasQuotaService = saasQuotaService;
    }

    @GetMapping("/{groupeId}/sondages")
    @Operation(summary = "Lister les votes et sondages d'une tontine avec résultats temps réel")
    public ResponseEntity<ApiResponse<List<SondageDto>>> listerSondages(
            @PathVariable UUID groupeId,
            @RequestHeader(value = "X-User-Id", required = false) UUID lecteurId) {
        return ResponseEntity.ok(ApiResponse.ok(sondageService.listerSondages(groupeId, lecteurId)));
    }

    @PostMapping("/{groupeId}/sondages")
    @Operation(summary = "Ouvrir un nouveau vote / sondage communautaire (Président / Créateur / Secrétaire)")
    public ResponseEntity<ApiResponse<SondageDto>> creerSondage(
            @PathVariable UUID groupeId,
            @Valid @RequestBody CreerSondageRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        saasQuotaService.verifierFonctionnalite(groupeId, "SONDAGES", "Votes & Sondages communautaires");
        SondageDto created = sondageService.creerSondage(groupeId, request, acteurId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Vote communautaire ouvert", created));
    }

    @PostMapping("/sondages/{sondageId}/voter")
    @Operation(summary = "Voter pour une option d'un sondage ouvert (1 vote unique par membre)")
    public ResponseEntity<ApiResponse<SondageDto>> voter(
            @PathVariable UUID sondageId,
            @Valid @RequestBody VoterSondageRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        SondageDto updated = sondageService.voter(sondageId, request, acteurId);
        return ResponseEntity.ok(ApiResponse.ok("Votre vote a été enregistré", updated));
    }

    @PutMapping("/sondages/{sondageId}/cloturer")
    @Operation(summary = "Clôturer un sondage et figer les résultats (Président / Créateur / Secrétaire)")
    public ResponseEntity<ApiResponse<SondageDto>> cloturerSondage(
            @PathVariable UUID sondageId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        SondageDto closed = sondageService.cloturerSondage(sondageId, acteurId);
        return ResponseEntity.ok(ApiResponse.ok("Sondage clôturé", closed));
    }
}
