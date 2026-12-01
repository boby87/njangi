package com.njangi.finances.paiement.controller;

import com.njangi.finances.common.ApiResponse;
import com.njangi.finances.paiement.dto.PreuveUploadResponse;
import com.njangi.finances.paiement.service.PreuveStockageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/v1/paiements/preuves")
@Tag(name = "Preuves de Paiement Cash", description = "Téléversement et consultation sécurisée des photos/scans de reçus signés (F-07a)")
public class PreuvePaiementController {

    private final PreuveStockageService stockageService;

    public PreuvePaiementController(PreuveStockageService stockageService) {
        this.stockageService = stockageService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Téléverser une photo ou un scan PDF de reçu Cash signé (max 5 Mo)")
    public ResponseEntity<ApiResponse<PreuveUploadResponse>> uploadPreuve(
            @RequestPart("fichier") MultipartFile fichier
    ) {
        PreuveUploadResponse response = stockageService.stocker(fichier);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Preuve de reçu enregistrée avec succès"));
    }

    @GetMapping("/{nomFichier}")
    @Operation(summary = "Consulter une preuve de paiement stockée")
    public ResponseEntity<Resource> consulterPreuve(@PathVariable String nomFichier) {
        Resource resource = stockageService.charger(nomFichier);
        String contentType = stockageService.determinerContentType(nomFichier);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + nomFichier + "\"")
                .body(resource);
    }
}
