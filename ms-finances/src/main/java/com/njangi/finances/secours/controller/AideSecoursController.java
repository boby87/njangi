package com.njangi.finances.secours.controller;

import com.njangi.finances.common.ApiResponse;
import com.njangi.finances.secours.dto.AideSecoursDtos.*;
import com.njangi.finances.secours.service.AideSecoursPdfService;
import com.njangi.finances.secours.service.AideSecoursService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cotisations/secours")
@Tag(name = "Caisse Secours & Solidarité", description = "Workflow de demande, approbation bureau, décaissement et reçu PDF d'aide secours (F-32)")
public class AideSecoursController {

    private final AideSecoursService secoursService;
    private final AideSecoursPdfService secoursPdfService;

    public AideSecoursController(AideSecoursService secoursService, AideSecoursPdfService secoursPdfService) {
        this.secoursService = secoursService;
        this.secoursPdfService = secoursPdfService;
    }

    @GetMapping("/groupe/{groupeId}")
    @Operation(summary = "Consulter le solde net de la Caisse Secours et toutes les demandes/décaissements d'une tontine")
    public ResponseEntity<ApiResponse<BilanCaisseSecoursDto>> bilanSecours(@PathVariable UUID groupeId) {
        return ResponseEntity.ok(ApiResponse.success(secoursService.obtenirBilanSecours(groupeId)));
    }

    @PostMapping
    @Operation(summary = "Déclarer un événement (décès, naissance, mariage, hospitalisation) et demander une aide secours")
    public ResponseEntity<ApiResponse<AideSecoursDto>> demanderAide(
            @Valid @RequestBody DemanderAideSecoursRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId
    ) {
        AideSecoursDto created = secoursService.demanderAide(request, acteurId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(created, "Demande d'aide secours enregistrée et transmise au bureau."));
    }

    @PutMapping("/{id}/decider")
    @Operation(summary = "Approuver ou rejeter une demande d'aide secours (Président / Trésorier / Créateur)")
    public ResponseEntity<ApiResponse<AideSecoursDto>> deciderAide(
            @PathVariable UUID id,
            @Valid @RequestBody DeciderAideSecoursRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId
    ) {
        AideSecoursDto updated = secoursService.deciderAide(id, request, acteurId);
        String msg = request.approuvee()
                ? "Demande d'aide secours approuvée par le bureau."
                : "Demande d'aide secours rejetée.";
        return ResponseEntity.ok(ApiResponse.success(updated, msg));
    }

    @PutMapping("/{id}/verser")
    @Operation(summary = "Décaisser officiellement une aide secours approuvée (Trésorier / Président / Créateur)")
    public ResponseEntity<ApiResponse<AideSecoursDto>> verserAide(
            @PathVariable UUID id,
            @Valid @RequestBody VerserAideSecoursRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId
    ) {
        AideSecoursDto updated = secoursService.verserAide(id, request, acteurId);
        return ResponseEntity.ok(ApiResponse.success(updated, "Décaissement secours enregistré avec succès."));
    }

    @GetMapping(value = "/{id}/recu-pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Télécharger le Bon de Décaissement Secours PDF certifié SHA-256")
    public ResponseEntity<byte[]> telechargerRecuPdf(@PathVariable UUID id) {
        AideSecoursDto aide = secoursService.obtenirParId(id);
        byte[] pdfBytes = secoursPdfService.genererBonDecaissementPdf(aide);
        String suffix = aide.referenceVersement() != null
                ? aide.referenceVersement()
                : id.toString().substring(0, 8);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"bon-secours-" + suffix + ".pdf\"")
                .body(pdfBytes);
    }
}
