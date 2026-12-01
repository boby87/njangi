package com.njangi.finances.paiement.service;

import com.njangi.finances.exception.ForbiddenException;
import com.njangi.finances.paiement.dto.WebhookPaiementRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Vérification cryptographique HMAC-SHA256 des webhooks opérateurs MTN MoMo & Orange Money (F-07b).
 */
@Service
public class WebhookSignatureVerifier {

    private static final Logger log = LoggerFactory.getLogger(WebhookSignatureVerifier.class);

    private final boolean verifySignature;
    private final String mtnSecret;
    private final String orangeSecret;

    public WebhookSignatureVerifier(
            @Value("${njangi.webhooks.verify-signature:false}") boolean verifySignature,
            @Value("${njangi.webhooks.mtn-secret:}") String mtnSecret,
            @Value("${njangi.webhooks.orange-secret:}") String orangeSecret
    ) {
        this.verifySignature = verifySignature;
        this.mtnSecret = mtnSecret;
        this.orangeSecret = orangeSecret;
    }

    public void verifier(String operateur, WebhookPaiementRequest request, String signatureRecue) {
        if (!verifySignature) {
            return;
        }
        String secret = resolveSecret(operateur);
        if (secret == null || secret.isBlank()) {
            log.error("Vérification webhook activée mais aucun secret configuré pour l'opérateur {}", operateur);
            throw new ForbiddenException("Secret webhook non configuré pour l'opérateur " + operateur);
        }
        if (signatureRecue == null || signatureRecue.isBlank()) {
            throw new ForbiddenException("En-tête de signature webhook X-Njangi-Webhook-Signature manquant.");
        }

        String payload = construirePayloadCanonique(operateur, request);
        String attendu = calculerHmacSha256(payload, secret);

        boolean ok = MessageDigest.isEqual(
                attendu.getBytes(StandardCharsets.UTF_8),
                signatureRecue.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)
        );
        if (!ok) {
            log.warn("Signature webhook invalide reçue pour opérateur={} ref={}", operateur, request.reference());
            throw new ForbiddenException("Signature cryptographique webhook invalide.");
        }
    }

    public String calculerHmacSha256(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(raw);
        } catch (Exception ex) {
            throw new IllegalStateException("Erreur de calcul HMAC-SHA256 webhook", ex);
        }
    }

    public String construirePayloadCanonique(String operateur, WebhookPaiementRequest request) {
        return (operateur != null ? operateur.toUpperCase(Locale.ROOT) : "")
                + "|" + (request.reference() != null ? request.reference() : "")
                + "|" + request.succes()
                + "|" + (request.referenceExterneOperateur() != null ? request.referenceExterneOperateur() : "");
    }

    private String resolveSecret(String operateur) {
        if (operateur == null) {
            return "";
        }
        String upper = operateur.toUpperCase(Locale.ROOT);
        if (upper.contains("ORANGE") || upper.equals("OM")) {
            return orangeSecret;
        }
        return mtnSecret;
    }
}
