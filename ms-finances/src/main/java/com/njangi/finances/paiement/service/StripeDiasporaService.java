package com.njangi.finances.paiement.service;

import com.njangi.finances.event.FinancesEventPublisher;
import com.njangi.finances.exception.BusinessException;
import com.njangi.finances.paiement.dto.CheckoutCarteResponseDto;
import com.njangi.finances.paiement.dto.DevisCarteDiasporaDto;
import com.njangi.finances.paiement.dto.InitierPaiementCarteRequest;
import com.njangi.finances.paiement.dto.PaiementDto;
import com.njangi.finances.paiement.dto.WebhookPaiementRequest;
import com.njangi.finances.paiement.entity.ModePaiement;
import com.njangi.finances.paiement.entity.Paiement;
import com.njangi.finances.paiement.entity.StatutPaiement;
import com.njangi.finances.paiement.repository.PaiementRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Paiements carte bancaire Diaspora (F-07c) : conversion EUR/USD/GBP/CAD -> XAF,
 * création de Stripe Checkout Session idempotente et vérification HMAC-SHA256 des webhooks Stripe.
 */
@Service
@Transactional
public class StripeDiasporaService {

    private static final Logger log = LoggerFactory.getLogger(StripeDiasporaService.class);
    private static final BigDecimal EUR_XAF_FIXED_PEG = new BigDecimal("655.9570");
    private static final long WEBHOOK_TOLERANCE_SECONDS = 300L;

    private final PaiementRepository paiementRepository;
    private final PaiementService paiementService;
    private final FinancesEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final RestClient stripeRestClient;

    private final String stripeSecretKey;
    private final String stripeWebhookSecret;
    private final String defaultBaseUrl;
    private final BigDecimal rateUsdXaf;
    private final BigDecimal rateGbpXaf;
    private final BigDecimal rateCadXaf;

    @Autowired
    public StripeDiasporaService(
            PaiementRepository paiementRepository,
            PaiementService paiementService,
            FinancesEventPublisher eventPublisher,
            ObjectMapper objectMapper,
            @Value("${njangi.stripe.secret-key:}") String stripeSecretKey,
            @Value("${njangi.stripe.webhook-secret:}") String stripeWebhookSecret,
            @Value("${njangi.stripe.api-base-url:https://api.stripe.com}") String stripeApiBaseUrl,
            @Value("${njangi.web.base-url:https://njangi.kopsdev.com}") String defaultBaseUrl,
            @Value("${njangi.stripe.rate-usd-xaf:605.0000}") BigDecimal rateUsdXaf,
            @Value("${njangi.stripe.rate-gbp-xaf:770.0000}") BigDecimal rateGbpXaf,
            @Value("${njangi.stripe.rate-cad-xaf:440.0000}") BigDecimal rateCadXaf
    ) {
        this.paiementRepository = paiementRepository;
        this.paiementService = paiementService;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
        this.stripeRestClient = RestClient.builder().baseUrl(stripeApiBaseUrl).build();
        this.stripeSecretKey = stripeSecretKey != null ? stripeSecretKey.trim() : "";
        this.stripeWebhookSecret = stripeWebhookSecret != null ? stripeWebhookSecret.trim() : "";
        this.defaultBaseUrl = defaultBaseUrl;
        this.rateUsdXaf = rateUsdXaf;
        this.rateGbpXaf = rateGbpXaf;
        this.rateCadXaf = rateCadXaf;
    }

    @Transactional(readOnly = true)
    public DevisCarteDiasporaDto calculerDevis(BigDecimal montantXaf, String devise) {
        if (montantXaf == null || montantXaf.compareTo(BigDecimal.valueOf(500)) < 0) {
            throw new BusinessException("Le montant minimum pour un paiement carte Diaspora est de 500 XAF.");
        }
        String code = normaliserDevise(devise);
        BigDecimal taux = obtenirTauxVersXaf(code);
        BigDecimal montantDevise = montantXaf.divide(taux, 2, RoundingMode.HALF_UP);
        return new DevisCarteDiasporaDto(montantXaf, code, montantDevise, taux, isStripeActif());
    }

    public CheckoutCarteResponseDto initierCheckoutCarte(InitierPaiementCarteRequest request) {
        DevisCarteDiasporaDto devis = calculerDevis(request.montantXaf(), request.devise());

        Optional<Paiement> existant = paiementRepository.findByCleIdempotence(request.cleIdempotence());
        if (existant.isPresent()) {
            Paiement p = existant.get();
            return new CheckoutCarteResponseDto(
                    paiementService.toDto(p),
                    p.getDeviseOrigine(),
                    p.getMontantDeviseOrigine() != null ? p.getMontantDeviseOrigine() : devis.montantDeviseOrigine(),
                    p.getTauxChange() != null ? p.getTauxChange() : devis.tauxChange(),
                    p.getStripeSessionId(),
                    null,
                    !isStripeActif()
            );
        }

        String reference = "CARD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        Paiement entity = new Paiement(
                null,
                request.cotisationId(),
                request.membreId(),
                request.groupeId(),
                request.montantXaf(),
                ModePaiement.CARTE_BANCAIRE,
                request.cleIdempotence(),
                reference,
                null,
                null,
                "STRIPE_" + devis.deviseOrigine(),
                StatutPaiement.EN_COURS
        );
        entity.setDeviseOrigine(devis.deviseOrigine());
        entity.setMontantDeviseOrigine(devis.montantDeviseOrigine());
        entity.setTauxChange(devis.tauxChange());
        entity.setCommentaire(
                request.commentaire() != null && !request.commentaire().isBlank()
                        ? request.commentaire()
                        : "Paiement Diaspora " + devis.montantDeviseOrigine() + " " + devis.deviseOrigine()
                                + " (taux " + devis.tauxChange() + " XAF)"
        );

        String stripeSessionId = null;
        String checkoutUrl = null;
        boolean modeSimulation = !isStripeActif();

        if (isStripeActif()) {
            Map<String, String> stripeSession = appelerStripeCheckoutApi(request, devis, reference);
            stripeSessionId = stripeSession.get("id");
            checkoutUrl = stripeSession.get("url");
            entity.setStripeSessionId(stripeSessionId);
        }

        Paiement saved = paiementRepository.save(entity);
        eventPublisher.publierPaiementInitie(
                saved.getId(), saved.getCotisationId(), saved.getMembreId(),
                saved.getGroupeId(), saved.getMontant(), saved.getModePaiement(), saved.getReference()
        );

        log.info("Paiement carte Diaspora initié : ref={}, montantXaf={}, devise={} {}, stripeActif={}",
                saved.getReference(), saved.getMontant(), devis.montantDeviseOrigine(), devis.deviseOrigine(), !modeSimulation);

        return new CheckoutCarteResponseDto(
                paiementService.toDto(saved),
                devis.deviseOrigine(),
                devis.montantDeviseOrigine(),
                devis.tauxChange(),
                stripeSessionId,
                checkoutUrl,
                modeSimulation
        );
    }

    public PaiementDto traiterWebhookStripe(String rawPayload, String stripeSignatureHeader) {
        verifierSignatureStripe(rawPayload, stripeSignatureHeader);

        JsonNode root;
        try {
            root = objectMapper.readTree(rawPayload);
        } catch (Exception ex) {
            throw new BusinessException("Payload JSON Stripe invalide : " + ex.getMessage());
        }

        String eventType = root.path("type").asString("");
        JsonNode dataObject = root.path("data").path("object");
        String sessionId = dataObject.path("id").asString("");
        String reference = dataObject.path("metadata").path("paiement_reference").asString("");

        if (reference.isBlank() && !sessionId.isBlank()) {
            reference = paiementRepository.findByStripeSessionId(sessionId)
                    .map(Paiement::getReference)
                    .orElse("");
        }
        if (reference.isBlank()) {
            throw new BusinessException("Référence paiement Njangi introuvable dans le webhook Stripe.");
        }

        boolean succes = "checkout.session.completed".equals(eventType)
                || "checkout.session.async_payment_succeeded".equals(eventType);
        boolean echec = "checkout.session.expired".equals(eventType)
                || "checkout.session.async_payment_failed".equals(eventType);

        if (!succes && !echec) {
            final String resolvedReference = reference;
            Paiement existing = paiementRepository.findByReference(resolvedReference)
                    .orElseThrow(() -> new BusinessException("Paiement introuvable : " + resolvedReference));
            return paiementService.toDto(existing);
        }

        String externalRef = dataObject.path("payment_intent").asString(sessionId);
        return paiementService.traiterWebhook(
                "STRIPE",
                new WebhookPaiementRequest(
                        reference,
                        null,
                        succes,
                        externalRef,
                        succes ? "Paiement carte Stripe confirmé (" + eventType + ")" : "Session Stripe expirée ou refusée (" + eventType + ")"
                )
        );
    }

    public void verifierSignatureStripe(String rawPayload, String signatureHeader) {
        if (stripeWebhookSecret.isBlank()) {
            return;
        }
        if (signatureHeader == null || signatureHeader.isBlank()) {
            throw new BusinessException("En-tête Stripe-Signature manquant.");
        }

        String timestamp = null;
        String v1Signature = null;
        for (String part : signatureHeader.split(",")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length == 2) {
                if ("t".equals(kv[0])) {
                    timestamp = kv[1];
                } else if ("v1".equals(kv[0])) {
                    v1Signature = kv[1];
                }
            }
        }

        if (timestamp == null || v1Signature == null) {
            throw new BusinessException("Format d'en-tête Stripe-Signature invalide.");
        }

        try {
            long ts = Long.parseLong(timestamp);
            long diff = Math.abs(Instant.now().getEpochSecond() - ts);
            if (diff > WEBHOOK_TOLERANCE_SECONDS) {
                throw new BusinessException("Webhook Stripe expiré (anti-rejeu > 5 min).");
            }
        } catch (NumberFormatException ex) {
            throw new BusinessException("Horodatage Stripe-Signature invalide.");
        }

        String expected = calculerHmacSha256Hex(timestamp + "." + rawPayload, stripeWebhookSecret);
        if (!MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                v1Signature.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8))) {
            throw new BusinessException("Signature Stripe-Signature invalide.");
        }
    }

    public boolean isStripeActif() {
        return !stripeSecretKey.isBlank();
    }

    private Map<String, String> appelerStripeCheckoutApi(
            InitierPaiementCarteRequest request,
            DevisCarteDiasporaDto devis,
            String reference
    ) {
        long unitAmountMinor = devis.montantDeviseOrigine()
                .multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();

        String successUrl = request.successUrl() != null && !request.successUrl().isBlank()
                ? request.successUrl()
                : defaultBaseUrl + "/paiements?stripe=success&ref=" + reference;
        String cancelUrl = request.cancelUrl() != null && !request.cancelUrl().isBlank()
                ? request.cancelUrl()
                : defaultBaseUrl + "/paiements?stripe=cancel&ref=" + reference;

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("mode", "payment");
        form.add("payment_method_types[0]", "card");
        form.add("success_url", successUrl);
        form.add("cancel_url", cancelUrl);
        form.add("line_items[0][quantity]", "1");
        form.add("line_items[0][price_data][currency]", devis.deviseOrigine().toLowerCase(Locale.ROOT));
        form.add("line_items[0][price_data][unit_amount]", String.valueOf(unitAmountMinor));
        form.add("line_items[0][price_data][product_data][name]", "Cotisation Njangi (" + request.montantXaf().toPlainString() + " XAF)");
        form.add("metadata[paiement_reference]", reference);
        form.add("metadata[groupe_id]", request.groupeId().toString());
        form.add("metadata[cotisation_id]", request.cotisationId().toString());
        if (request.emailPayeur() != null && request.emailPayeur().contains("@")) {
            form.add("customer_email", request.emailPayeur().trim());
        }

        try {
            String body = stripeRestClient.post()
                    .uri("/v1/checkout/sessions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + stripeSecretKey)
                    .header("Idempotency-Key", request.cleIdempotence())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(String.class);

            JsonNode node = objectMapper.readTree(body);
            String id = node.path("id").asString("");
            String url = node.path("url").asString("");
            if (id.isBlank() || url.isBlank()) {
                throw new BusinessException("Réponse Stripe Checkout incomplète.");
            }
            return Map.of("id", id, "url", url);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Erreur lors de la création de la session Stripe Checkout : {}", ex.getMessage());
            throw new BusinessException("Impossible de contacter Stripe Checkout pour le moment. Réessayez.");
        }
    }

    private String normaliserDevise(String devise) {
        String code = devise == null ? "EUR" : devise.trim().toUpperCase(Locale.ROOT);
        return switch (code) {
            case "EUR", "USD", "GBP", "CAD" -> code;
            default -> throw new BusinessException("Devise Diaspora non supportée : " + devise + ". Utilisez EUR, USD, GBP ou CAD.");
        };
    }

    private BigDecimal obtenirTauxVersXaf(String devise) {
        return switch (devise) {
            case "EUR" -> EUR_XAF_FIXED_PEG;
            case "USD" -> rateUsdXaf;
            case "GBP" -> rateGbpXaf;
            case "CAD" -> rateCadXaf;
            default -> throw new BusinessException("Devise non supportée : " + devise);
        };
    }

    static String calculerHmacSha256Hex(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (GeneralSecurityException ex) {
            throw new BusinessException("Erreur cryptographique HMAC-SHA256 Stripe : " + ex.getMessage());
        }
    }
}
