package com.njangi.finances.paiement.controller;

import com.njangi.finances.common.ApiResponse;
import com.njangi.finances.paiement.dto.*;
import com.njangi.finances.paiement.service.PaiementService;
import com.njangi.finances.paiement.service.RecuPdfService;
import com.njangi.finances.paiement.service.StripeDiasporaService;
import com.njangi.finances.paiement.service.WebhookSignatureVerifier;
import com.njangi.finances.security.FinancesRbacService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/paiements")
@Tag(name = "Paiements & Caisse", description = "Règlements Cash avec preuve obligatoire, Mobile Money MTN/Orange, Carte Diaspora Stripe et webhooks idempotents")
public class PaiementController {

    private final PaiementService paiementService;
    private final FinancesRbacService rbacService;
    private final RecuPdfService recuPdfService;
    private final WebhookSignatureVerifier webhookSignatureVerifier;
    private final StripeDiasporaService stripeDiasporaService;

    @Autowired
    public PaiementController(PaiementService paiementService,
                              FinancesRbacService rbacService,
                              RecuPdfService recuPdfService,
                              WebhookSignatureVerifier webhookSignatureVerifier,
                              StripeDiasporaService stripeDiasporaService) {
        this.paiementService = paiementService;
        this.rbacService = rbacService;
        this.recuPdfService = recuPdfService;
        this.webhookSignatureVerifier = webhookSignatureVerifier;
        this.stripeDiasporaService = stripeDiasporaService;
    }

    @PostMapping("/cash")
    @Operation(summary = "Initier un règlement en espèces (Cash) avec preuve (reçu signé) obligatoire")
    public ResponseEntity<ApiResponse<PaiementDto>> initierPaiementCash(
            @Valid @RequestBody InitierPaiementCashRequest request) {
        PaiementDto dto = paiementService.initierPaiementCash(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dto, "Paiement en espèces soumis, en attente de validation du trésorier"));
    }

    @PutMapping("/{id}/valider-cash")
    @Operation(summary = "Valider ou rejeter un paiement en espèces (action réservée au Trésorier / Président, ACID)")
    public ResponseEntity<ApiResponse<PaiementDto>> validerPaiementCash(
            @PathVariable UUID id,
            @Valid @RequestBody ValiderPaiementCashRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId) {
        PaiementDto existant = paiementService.obtenirParId(id);
        rbacService.verifierRole(existant.groupeId(), acteurId, "TRESORIER", "PRESIDENT", "CREATEUR");
        PaiementDto dto = paiementService.validerPaiementCash(id, request);
        String message = request.valide() ? "Paiement Cash validé avec succès" : "Paiement Cash rejeté";
        return ResponseEntity.ok(ApiResponse.success(dto, message));
    }

    @PostMapping("/mobile-money")
    @Operation(summary = "Initier un paiement Mobile Money (MTN MoMo ou Orange Money) avec clé d'idempotence")
    public ResponseEntity<ApiResponse<PaiementDto>> initierPaiementMobileMoney(
            @Valid @RequestBody InitierPaiementMobileMoneyRequest request) {
        PaiementDto dto = paiementService.initierPaiementMobileMoney(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dto, "Demande de paiement Mobile Money initiée avec succès"));
    }

    @GetMapping("/carte/devis")
    @Operation(summary = "Calculer la conversion Diaspora EUR/USD/GBP/CAD -> XAF pour paiement par carte (F-07c)")
    public ResponseEntity<ApiResponse<DevisCarteDiasporaDto>> calculerDevisCarte(
            @RequestParam BigDecimal montantXaf,
            @RequestParam(defaultValue = "EUR") String devise) {
        DevisCarteDiasporaDto devis = stripeDiasporaService.calculerDevis(montantXaf, devise);
        return ResponseEntity.ok(ApiResponse.success(devis));
    }

    @PostMapping("/carte/checkout")
    @Operation(summary = "Initier un paiement carte bancaire Diaspora via Stripe Checkout (EUR/USD/GBP/CAD -> XAF)")
    public ResponseEntity<ApiResponse<CheckoutCarteResponseDto>> initierCheckoutCarte(
            @Valid @RequestBody InitierPaiementCarteRequest request) {
        CheckoutCarteResponseDto res = stripeDiasporaService.initierCheckoutCarte(request);
        String msg = res.modeSimulation()
                ? "Paiement carte Diaspora enregistré (mode test : renseignez STRIPE_SECRET_KEY pour ouvrir Stripe Checkout)"
                : "Session Stripe Checkout créée avec succès";
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(res, msg));
    }

    @PostMapping("/webhooks/stripe")
    @Operation(summary = "Webhook officiel Stripe Checkout avec vérification HMAC-SHA256 Stripe-Signature")
    public ResponseEntity<ApiResponse<PaiementDto>> traiterWebhookStripe(
            @RequestBody String rawPayload,
            @RequestHeader(value = "Stripe-Signature", required = false) String stripeSignature) {
        PaiementDto dto = stripeDiasporaService.traiterWebhookStripe(rawPayload, stripeSignature);
        return ResponseEntity.ok(ApiResponse.success(dto, "Webhook Stripe traité avec succès"));
    }

    @PostMapping("/webhooks/{operateur}")
    @Operation(summary = "Webhook de notification idempotent pour MTN MoMo et Orange Money (avec vérification HMAC-SHA256)")
    public ResponseEntity<ApiResponse<PaiementDto>> traiterWebhook(
            @PathVariable String operateur,
            @Valid @RequestBody WebhookPaiementRequest request,
            @RequestHeader(value = "X-Njangi-Webhook-Signature", required = false) String signature) {
        webhookSignatureVerifier.verifier(operateur, request, signature);
        PaiementDto dto = paiementService.traiterWebhook(operateur, request);
        return ResponseEntity.ok(ApiResponse.success(dto, "Notification webhook traitée avec succès"));
    }

    @GetMapping(value = "/{id}/recu-pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Télécharger le reçu de paiement PDF certifié avec empreinte SHA-256 (F-07d)")
    public ResponseEntity<byte[]> telechargerRecuPdf(@PathVariable UUID id) {
        PaiementDto paiement = paiementService.obtenirParId(id);
        byte[] pdfBytes = recuPdfService.genererRecuPdf(paiement);
        String filename = "recu-njangi-" + (paiement.reference() != null ? paiement.reference() : id) + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(pdfBytes);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtenir les détails d'un paiement par ID")
    public ResponseEntity<ApiResponse<PaiementDto>> obtenirParId(@PathVariable UUID id) {
        PaiementDto dto = paiementService.obtenirParId(id);
        return ResponseEntity.ok(ApiResponse.success(dto));
    }

    @GetMapping("/cotisation/{cotisationId}")
    @Operation(summary = "Lister les paiements associés à une cotisation")
    public ResponseEntity<ApiResponse<List<PaiementDto>>> obtenirParCotisation(@PathVariable UUID cotisationId) {
        List<PaiementDto> dtos = paiementService.obtenirParCotisation(cotisationId);
        return ResponseEntity.ok(ApiResponse.success(dtos));
    }

    @GetMapping("/groupe/{groupeId}")
    @Operation(summary = "Lister tous les paiements d'un groupe")
    public ResponseEntity<ApiResponse<List<PaiementDto>>> obtenirParGroupe(@PathVariable UUID groupeId) {
        List<PaiementDto> dtos = paiementService.obtenirParGroupe(groupeId);
        return ResponseEntity.ok(ApiResponse.success(dtos));
    }

    @GetMapping("/membre/{membreId}")
    @Operation(summary = "Lister tous les paiements effectués par un membre")
    public ResponseEntity<ApiResponse<List<PaiementDto>>> obtenirParMembre(@PathVariable UUID membreId) {
        List<PaiementDto> dtos = paiementService.obtenirParMembre(membreId);
        return ResponseEntity.ok(ApiResponse.success(dtos));
    }
}
