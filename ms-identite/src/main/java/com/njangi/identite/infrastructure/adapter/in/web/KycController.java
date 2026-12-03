package com.njangi.identite.infrastructure.adapter.in.web;

import com.njangi.identite.application.dto.ApiResponse;
import com.njangi.identite.application.dto.DecisionKycRequest;
import com.njangi.identite.application.dto.DossierKycDto;
import com.njangi.identite.application.service.JwtService;
import com.njangi.identite.application.service.KycService;
import com.njangi.identite.domain.exception.BusinessException;
import com.njangi.identite.domain.model.TypeDocumentKyc;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/membres/kyc")
@Tag(name = "Vérification KYC", description = "Soumission sécurisée CNI/Passeport (magic-bytes + SHA-256) et validation bureau (F-01b)")
public class KycController {

    private final KycService kycService;
    private final JwtService jwtService;

    public KycController(KycService kycService, JwtService jwtService) {
        this.kycService = kycService;
        this.jwtService = jwtService;
    }

    @GetMapping("/mon-dossier")
    @Operation(summary = "Consulter le dernier dossier KYC soumis par l'utilisateur connecté")
    public ResponseEntity<ApiResponse<DossierKycDto>> obtenirMonDossier(
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        UUID userId = resolveUserId(headerUserId, authHeader);
        DossierKycDto dto = kycService.obtenirMonDossier(userId).orElse(null);
        return ResponseEntity.ok(ApiResponse.success("Statut KYC récupéré", dto));
    }

    @PostMapping(value = "/soumettre", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Soumettre une pièce d'identité (CNI, Passeport, Permis de séjour — max 5 Mo, JPEG/PNG/PDF)")
    public ResponseEntity<ApiResponse<DossierKycDto>> soumettre(
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam("fichier") MultipartFile fichier,
            @RequestParam("typeDocument") TypeDocumentKyc typeDocument,
            @RequestParam(value = "numeroDocument", required = false) String numeroDocument
    ) {
        UUID userId = resolveUserId(headerUserId, authHeader);
        try {
            DossierKycDto dto = kycService.soumettreDocument(
                    userId,
                    typeDocument,
                    numeroDocument,
                    fichier.getOriginalFilename(),
                    fichier.getBytes()
            );
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(ApiResponse.success("Pièce d'identité soumise pour vérification KYC", dto));
        } catch (IOException e) {
            throw new BusinessException("Impossible de lire le fichier envoyé : " + e.getMessage());
        }
    }

    @GetMapping("/en-attente")
    @Operation(summary = "Lister les dossiers KYC en attente de validation (responsables de bureau)")
    public ResponseEntity<ApiResponse<List<DossierKycDto>>> listerEnAttente(
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        UUID acteurId = resolveUserId(headerUserId, authHeader);
        return ResponseEntity.ok(ApiResponse.success("Dossiers KYC en attente", kycService.listerEnAttente(acteurId)));
    }

    @PutMapping("/{id}/decision")
    @Operation(summary = "Approuver ou rejeter un dossier KYC (Président / Trésorier / Secrétaire / Auditeur)")
    public ResponseEntity<ApiResponse<DossierKycDto>> decider(
            @PathVariable UUID id,
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @Valid @RequestBody DecisionKycRequest request
    ) {
        UUID acteurId = resolveUserId(headerUserId, authHeader);
        DossierKycDto dto = kycService.decider(id, acteurId, request);
        return ResponseEntity.ok(ApiResponse.success("Décision KYC enregistrée", dto));
    }

    @GetMapping("/{id}/document")
    @Operation(summary = "Télécharger le document KYC (propriétaire ou vérificateur bureau habilité)")
    public ResponseEntity<byte[]> telechargerDocument(
            @PathVariable UUID id,
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        UUID acteurId = resolveUserId(headerUserId, authHeader);
        KycService.DocumentTelecharge doc = kycService.telechargerDocument(id, acteurId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(doc.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + doc.nomFichier() + "\"")
                .body(doc.contenu());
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
