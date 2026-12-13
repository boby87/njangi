package com.njangi.finances.njangiv2.controller;

import com.njangi.finances.common.ApiResponse;
import com.njangi.finances.njangiv2.dto.NjangiV2Dtos.*;
import com.njangi.finances.njangiv2.service.NjangiV2Service;
import com.njangi.finances.security.SaasQuotaFinancesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cotisations")
@Tag(name = "Pratiques Njangi V2", description = "Prêts & Cassation (F-26), Parts multiples & Demi-parts (F-27), Enchères / Vente de la bouffe (F-28)")
public class NjangiV2Controller {

    private final NjangiV2Service njangiV2Service;
    private final SaasQuotaFinancesService saasQuotaService;

    public NjangiV2Controller(
            NjangiV2Service njangiV2Service,
            SaasQuotaFinancesService saasQuotaService
    ) {
        this.njangiV2Service = njangiV2Service;
        this.saasQuotaService = saasQuotaService;
    }

    // ---- F-27 : Parts multiples & Demi-parts ----

    @GetMapping("/parts/groupe/{groupeId}")
    @Operation(summary = "Lister les parts et demi-parts attribuées aux membres d'une tontine")
    public ResponseEntity<ApiResponse<List<PartMembreDto>>> listerParts(@PathVariable UUID groupeId) {
        return ResponseEntity.ok(ApiResponse.success(njangiV2Service.listerPartsGroupe(groupeId)));
    }

    @PutMapping("/parts/groupe/{groupeId}")
    @Operation(summary = "Définir ou modifier le nombre de parts (0.5 à 10) d'un membre")
    public ResponseEntity<ApiResponse<PartMembreDto>> definirPart(
            @PathVariable UUID groupeId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @Valid @RequestBody DefinirPartMembreRequest request
    ) {
        saasQuotaService.verifierFonctionnalite(groupeId, "NJANGI_V2", "Parts multiples & Demi-parts (Njangi V2)");
        PartMembreDto saved = njangiV2Service.definirPartMembre(groupeId, request, acteurId);
        return ResponseEntity.ok(ApiResponse.success(saved, "Parts du membre enregistrées"));
    }

    // ---- F-26 : Prêts sur caisse & Cassation ----

    @GetMapping("/prets/groupe/{groupeId}")
    @Operation(summary = "Lister les prêts sur la caisse d'une tontine")
    public ResponseEntity<ApiResponse<List<PretCaisseDto>>> listerPrets(@PathVariable UUID groupeId) {
        return ResponseEntity.ok(ApiResponse.success(njangiV2Service.listerPretsGroupe(groupeId)));
    }

    @PostMapping("/prets")
    @Operation(summary = "Accorder un prêt sur la caisse de réserve/épargne à un membre")
    public ResponseEntity<ApiResponse<PretCaisseDto>> accorderPret(
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @Valid @RequestBody AccorderPretRequest request
    ) {
        saasQuotaService.verifierFonctionnalite(request.groupeId(), "NJANGI_V2", "Prêts sur caisse & Cassation (Njangi V2)");
        PretCaisseDto created = njangiV2Service.accorderPret(request, acteurId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(created, "Prêt sur caisse accordé avec succès"));
    }

    @PostMapping("/prets/{pretId}/rembourser")
    @Operation(summary = "Enregistrer un remboursement partiel ou total sur un prêt")
    public ResponseEntity<ApiResponse<PretCaisseDto>> rembourserPret(
            @PathVariable UUID pretId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @Valid @RequestBody RembourserPretRequest request
    ) {
        PretCaisseDto updated = njangiV2Service.rembourserPret(pretId, request, acteurId);
        return ResponseEntity.ok(ApiResponse.success(updated, "Remboursement enregistré"));
    }

    @GetMapping("/prets/groupe/{groupeId}/cassation")
    @Operation(summary = "Calculer le bilan de Cassation de fin de session (intérêts prêts + enchères répartis au prorata des parts)")
    public ResponseEntity<ApiResponse<BilanCassationDto>> bilanCassation(@PathVariable UUID groupeId) {
        return ResponseEntity.ok(ApiResponse.success(njangiV2Service.calculerBilanCassation(groupeId)));
    }

    // ---- F-28 : Enchères / Vente de la bouffe ----

    @GetMapping("/encheres/groupe/{groupeId}")
    @Operation(summary = "Lister les ventes aux enchères (vente de la bouffe) d'une tontine")
    public ResponseEntity<ApiResponse<List<EncherePotDto>>> listerEncheres(@PathVariable UUID groupeId) {
        return ResponseEntity.ok(ApiResponse.success(njangiV2Service.listerEncheresGroupe(groupeId)));
    }

    @PostMapping("/encheres")
    @Operation(summary = "Ouvrir une vente aux enchères sur le pot du jour")
    public ResponseEntity<ApiResponse<EncherePotDto>> ouvrirEnchere(
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @Valid @RequestBody OuvrirEnchereRequest request
    ) {
        saasQuotaService.verifierFonctionnalite(request.groupeId(), "NJANGI_V2", "Vente de la bouffe / Enchères (Njangi V2)");
        EncherePotDto created = njangiV2Service.ouvrirEnchere(request, acteurId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(created, "Enchère ouverte sur le pot du jour"));
    }

    @PostMapping("/encheres/{enchereId}/offres")
    @Operation(summary = "Placer une offre croissante sur une vente aux enchères ouverte")
    public ResponseEntity<ApiResponse<EncherePotDto>> placerOffre(
            @PathVariable UUID enchereId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @Valid @RequestBody PlacerOffreEnchereRequest request
    ) {
        EncherePotDto updated = njangiV2Service.placerOffre(enchereId, request, acteurId);
        return ResponseEntity.ok(ApiResponse.success(updated, "Enchère enregistrée"));
    }

    @PutMapping("/encheres/{enchereId}/adjuger")
    @Operation(summary = "Clôturer et adjuger le pot au meilleur enchérisseur")
    public ResponseEntity<ApiResponse<EncherePotDto>> adjugerEnchere(
            @PathVariable UUID enchereId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId
    ) {
        EncherePotDto closed = njangiV2Service.adjugerEnchere(enchereId, acteurId);
        return ResponseEntity.ok(ApiResponse.success(closed, "Pot adjugé au meilleur enchérisseur"));
    }
}
