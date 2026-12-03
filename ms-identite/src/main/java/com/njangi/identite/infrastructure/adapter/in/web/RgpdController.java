package com.njangi.identite.infrastructure.adapter.in.web;

import com.njangi.identite.application.dto.ApiResponse;
import com.njangi.identite.application.dto.ConsentementRgpdRequest;
import com.njangi.identite.application.dto.RgpdExportDto;
import com.njangi.identite.application.dto.UtilisateurDto;
import com.njangi.identite.application.service.JwtService;
import com.njangi.identite.application.service.RgpdService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth/rgpd")
@Tag(name = "Conformité RGPD", description = "Export portable JSON des données personnelles, consentement CGU et droit à l'oubli / anonymisation (F-24)")
public class RgpdController {

    private final RgpdService rgpdService;
    private final JwtService jwtService;

    public RgpdController(RgpdService rgpdService, JwtService jwtService) {
        this.rgpdService = rgpdService;
        this.jwtService = jwtService;
    }

    @GetMapping("/export")
    @Operation(summary = "Exporter mes données personnelles au format JSON portable (RGPD Art. 15 & 20)")
    public ResponseEntity<ApiResponse<RgpdExportDto>> exporterDonnees(
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        UUID userId = resolveUserId(headerUserId, authHeader);
        RgpdExportDto export = rgpdService.exporterDonneesPersonnelles(userId);
        return ResponseEntity.ok(ApiResponse.success("Export RGPD généré avec succès", export));
    }

    @PostMapping("/consentement")
    @Operation(summary = "Enregistrer ou renouveler le consentement CGU / Politique de confidentialité")
    public ResponseEntity<ApiResponse<UtilisateurDto>> enregistrerConsentement(
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody ConsentementRgpdRequest request
    ) {
        UUID userId = resolveUserId(headerUserId, authHeader);
        UtilisateurDto dto = rgpdService.enregistrerConsentement(userId, request);
        return ResponseEntity.ok(ApiResponse.success("Consentement RGPD enregistré", dto));
    }

    @DeleteMapping("/compte")
    @Operation(summary = "Supprimer / anonymiser définitivement mon compte (RGPD Art. 17)")
    public ResponseEntity<ApiResponse<Void>> anonymiserCompte(
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        UUID userId = resolveUserId(headerUserId, authHeader);
        rgpdService.anonymiserCompte(userId);
        return ResponseEntity.ok(ApiResponse.success(
                "Votre compte a été anonymisé et toutes vos sessions ont été révoquées conformément au RGPD.",
                null
        ));
    }

    private UUID resolveUserId(UUID headerUserId, String authHeader) {
        if (headerUserId != null) {
            return headerUserId;
        }
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return jwtService.extractUserId(authHeader.substring(7));
        }
        throw new IllegalArgumentException("Identifiant utilisateur manquant");
    }
}
