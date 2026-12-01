package com.njangi.finances.paiement.service;

import com.njangi.finances.exception.ForbiddenException;
import com.njangi.finances.paiement.dto.PaiementDto;
import com.njangi.finances.paiement.dto.WebhookPaiementRequest;
import com.njangi.finances.paiement.entity.ModePaiement;
import com.njangi.finances.paiement.entity.StatutPaiement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RecuPdfAndWebhookTest {

    @Test
    @DisplayName("Génère un document PDF valide (%PDF-) pour un paiement Cash validé")
    void testGenererRecuPdfValide() {
        RecuPdfService pdfService = new RecuPdfService();
        PaiementDto dto = new PaiementDto(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                BigDecimal.valueOf(50000),
                ModePaiement.CASH,
                "idemp-pdf-001",
                "CASH-ABCD1234",
                "/api/v1/paiements/preuves/preuve-1.jpg",
                null,
                "ESPECES",
                StatutPaiement.VALIDE,
                UUID.randomUUID(),
                LocalDateTime.now(),
                "Cotisation mensuelle validée",
                LocalDateTime.now(),
                LocalDateTime.now()
        );

        byte[] pdf = pdfService.genererRecuPdf(dto);

        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    @Test
    @DisplayName("Vérifie la signature HMAC-SHA256 d'un webhook MTN MoMo et rejette une signature falsifiée")
    void testWebhookSignatureHmac() {
        WebhookSignatureVerifier verifier = new WebhookSignatureVerifier(true, "secret-mtn-2026", "secret-om-2026");
        WebhookPaiementRequest req = new WebhookPaiementRequest("MOMO-123456", "idemp-1", true, "EXT-999", "OK");
        String payload = verifier.construirePayloadCanonique("MTN_MOMO", req);
        String validSig = verifier.calculerHmacSha256(payload, "secret-mtn-2026");

        assertThatCode(() -> verifier.verifier("MTN_MOMO", req, validSig)).doesNotThrowAnyException();

        assertThatThrownBy(() -> verifier.verifier("MTN_MOMO", req, "fausse-signature-hex"))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("Signature");
    }
}
