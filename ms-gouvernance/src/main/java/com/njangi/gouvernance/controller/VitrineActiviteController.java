package com.njangi.gouvernance.controller;

import com.njangi.gouvernance.dto.ApiResponse;
import com.njangi.gouvernance.dto.VitrineDtos.*;
import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.service.ActiviteMediaStorageService;
import com.njangi.gouvernance.service.SaasQuotaGouvernanceService;
import com.njangi.gouvernance.service.VitrineActiviteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/groupes")
@Tag(name = "Vitrine & Activités de la Tontine", description = "Page d'accueil dédiée par tontine, événements, galerie photos et vidéos (F-30)")
public class VitrineActiviteController {

    private final VitrineActiviteService vitrineService;
    private final SaasQuotaGouvernanceService saasQuotaService;

    public VitrineActiviteController(
            VitrineActiviteService vitrineService,
            SaasQuotaGouvernanceService saasQuotaService
    ) {
        this.vitrineService = vitrineService;
        this.saasQuotaService = saasQuotaService;
    }

    @GetMapping("/vitrine/{slug}")
    @Operation(summary = "Afficher la page vitrine d'une tontine et ses activités (publiques + privées si membre connecté)")
    public ResponseEntity<ApiResponse<VitrineGroupeDto>> obtenirVitrine(
            @PathVariable String slug,
            @RequestHeader(value = "X-User-Id", required = false) UUID lecteurId) {
        return ResponseEntity.ok(ApiResponse.ok(vitrineService.obtenirVitrine(slug, lecteurId)));
    }

    @GetMapping("/vitrine/medias/{mediaId}")
    @Operation(summary = "Diffuser une photo ou vidéo d'activité d'une tontine")
    public ResponseEntity<byte[]> obtenirMedia(
            @PathVariable UUID mediaId,
            @RequestHeader(value = "X-User-Id", required = false) UUID lecteurId) {
        ActiviteMediaStorageService.MediaCharge media = vitrineService.chargerMedia(mediaId, lecteurId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(media.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(10)).cachePublic())
                .body(media.contenu());
    }

    @PostMapping("/{groupeId}/activites")
    @Operation(summary = "Publier un nouvel événement / activité sur la page de la tontine (Président / Créateur / Secrétaire)")
    public ResponseEntity<ApiResponse<ActiviteGroupeDto>> creerActivite(
            @PathVariable UUID groupeId,
            @Valid @RequestBody CreerActiviteRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        saasQuotaService.verifierFonctionnalite(groupeId, "VITRINE", "Page Vitrine & Galerie Photos/Vidéos");
        ActiviteGroupeDto created = vitrineService.creerActivite(groupeId, request, acteurId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Activité publiée sur la page de la tontine", created));
    }

    @PostMapping(value = "/activites/{activiteId}/medias", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Téléverser une photo (max 5 Mo) ou vidéo (max 15 Mo) pour une activité (Président / Créateur / Secrétaire)")
    public ResponseEntity<ApiResponse<MediaActiviteDto>> ajouterMedia(
            @PathVariable UUID activiteId,
            @RequestParam("fichier") MultipartFile fichier,
            @RequestParam(value = "legende", required = false) String legende,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        UUID groupeId = vitrineService.trouverGroupeIdParActivite(activiteId);
        saasQuotaService.verifierFonctionnalite(groupeId, "VITRINE", "Page Vitrine & Galerie Photos/Vidéos");
        try {
            MediaActiviteDto saved = vitrineService.ajouterMedia(
                    activiteId,
                    fichier.getOriginalFilename(),
                    fichier.getBytes(),
                    legende,
                    acteurId
            );
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(ApiResponse.ok("Média ajouté avec succès", saved));
        } catch (IOException e) {
            throw new BusinessException("Impossible de lire le fichier envoyé : " + e.getMessage());
        }
    }

    @DeleteMapping("/activites/{activiteId}")
    @Operation(summary = "Supprimer une activité et ses médias associés (Président / Créateur / Secrétaire)")
    public ResponseEntity<ApiResponse<Void>> supprimerActivite(
            @PathVariable UUID activiteId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        vitrineService.supprimerActivite(activiteId, acteurId);
        return ResponseEntity.ok(ApiResponse.ok("Activité supprimée", null));
    }
}
