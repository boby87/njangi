package com.njangi.engagement.notification.controller;

import com.njangi.engagement.common.ApiResponse;
import com.njangi.engagement.notification.service.WhatsAppCloudService;
import com.njangi.engagement.security.EngagementRbacService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications/whatsapp")
@Tag(name = "WhatsApp Cloud API", description = "Statut, webhook officiel Meta et test d'envoi via WhatsApp Cloud API (F-16)")
public class WhatsAppController {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppController.class);

    private final WhatsAppCloudService whatsAppCloudService;
    private final EngagementRbacService rbacService;
    private final String webhookVerifyToken;
    private final String appSecret;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    public WhatsAppController(
            WhatsAppCloudService whatsAppCloudService,
            EngagementRbacService rbacService,
            @Value("${njangi.whatsapp.webhook-verify-token:}") String webhookVerifyToken,
            @Value("${njangi.whatsapp.app-secret:}") String appSecret
    ) {
        this.whatsAppCloudService = whatsAppCloudService;
        this.rbacService = rbacService;
        this.webhookVerifyToken = webhookVerifyToken != null ? webhookVerifyToken.trim() : "";
        this.appSecret = appSecret != null ? appSecret.trim() : "";
    }

    public record TestWhatsAppRequest(
            String telephone,
            String template,
            String langue,
            String message
    ) {
    }

    @GetMapping("/statut")
    @Operation(summary = "Vérifier si Meta WhatsApp Cloud API est configurée sur le serveur")
    public ResponseEntity<ApiResponse<Map<String, Object>>> statut() {
        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "actif", whatsAppCloudService.isActif(),
                "apiVersion", whatsAppCloudService.getApiVersion(),
                "webhookConfigure", !webhookVerifyToken.isBlank(),
                "otpTemplateConfigure", !whatsAppCloudService.getOtpTemplate().isBlank(),
                "rappelTemplateConfigure", !whatsAppCloudService.getReminderTemplate().isBlank(),
                "rappelsWhatsAppActifs", whatsAppCloudService.isRappelActif()
        )));
    }

    /**
     * Handshake officiel Meta Webhooks (GET) :
     * Meta appelle GET /api/v1/notifications/whatsapp/webhook?hub.mode=subscribe&hub.verify_token=...&hub.challenge=...
     * et attend le challenge brut en text/plain (HTTP 200).
     */
    @GetMapping(value = "/webhook", produces = MediaType.TEXT_PLAIN_VALUE)
    @Operation(summary = "Vérification du webhook Meta WhatsApp Cloud API (hub.challenge)")
    public ResponseEntity<String> verifierWebhook(
            @RequestParam(name = "hub.mode", required = false) String mode,
            @RequestParam(name = "hub.verify_token", required = false) String verifyToken,
            @RequestParam(name = "hub.challenge", required = false) String challenge
    ) {
        if (webhookVerifyToken.isBlank()) {
            log.warn("[WHATSAPP-WEBHOOK] WHATSAPP_WEBHOOK_VERIFY_TOKEN non configuré côté serveur.");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("VERIFY_TOKEN_NOT_CONFIGURED");
        }
        if ("subscribe".equals(mode)
                && verifyToken != null
                && challenge != null
                && MessageDigest.isEqual(
                        webhookVerifyToken.getBytes(StandardCharsets.UTF_8),
                        verifyToken.getBytes(StandardCharsets.UTF_8))) {
            log.info("[WHATSAPP-WEBHOOK] Handshake Meta vérifié avec succès.");
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_PLAIN)
                    .body(challenge);
        }
        log.warn("[WHATSAPP-WEBHOOK] Échec de vérification du token Meta (mode={}).", mode);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body("INVALID_VERIFY_TOKEN");
    }

    /**
     * Réception des notifications Meta Webhooks (statuts sent / delivered / read / failed et messages entrants).
     */
    @PostMapping(value = "/webhook", produces = MediaType.TEXT_PLAIN_VALUE)
    @Operation(summary = "Recevoir les événements Meta WhatsApp Webhooks avec vérification X-Hub-Signature-256")
    public ResponseEntity<String> recevoirWebhook(
            @RequestBody String rawPayload,
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signatureHeader
    ) {
        if (!appSecret.isBlank() && !WhatsAppCloudService.verifierSignatureMeta(rawPayload, signatureHeader, appSecret)) {
            log.warn("[WHATSAPP-WEBHOOK] Signature X-Hub-Signature-256 invalide rejetée.");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("INVALID_SIGNATURE");
        }
        log.info("[WHATSAPP-WEBHOOK] Événement Meta reçu ({} octets).", rawPayload != null ? rawPayload.length() : 0);
        journaliserStatutsWebhook(rawPayload);
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body("EVENT_RECEIVED");
    }

    private void journaliserStatutsWebhook(String rawPayload) {
        if (rawPayload == null || rawPayload.isBlank()) {
            return;
        }
        try {
            Object parsed = objectMapper.readValue(rawPayload, Map.class);
            if (!(parsed instanceof Map<?, ?> root) || !(root.get("entry") instanceof List<?> entries)) {
                return;
            }
            for (Object entryObj : entries) {
                if (!(entryObj instanceof Map<?, ?> entry) || !(entry.get("changes") instanceof List<?> changes)) {
                    continue;
                }
                for (Object changeObj : changes) {
                    if (!(changeObj instanceof Map<?, ?> change)
                            || !(change.get("value") instanceof Map<?, ?> value)
                            || !(value.get("statuses") instanceof List<?> statuses)) {
                        continue;
                    }
                    for (Object statusObj : statuses) {
                        if (!(statusObj instanceof Map<?, ?> st)) {
                            continue;
                        }
                        String status = text(st.get("status"));
                        String recipient = text(st.get("recipient_id"));
                        String msgId = text(st.get("id"));
                        if ("failed".equalsIgnoreCase(status)) {
                            String code = "";
                            String title = "";
                            String details = "";
                            if (st.get("errors") instanceof List<?> errors && !errors.isEmpty()
                                    && errors.get(0) instanceof Map<?, ?> err) {
                                code = text(err.get("code"));
                                title = text(err.get("title"));
                                details = err.get("error_data") instanceof Map<?, ?> ed
                                        ? text(ed.get("details"))
                                        : text(err.get("message"));
                            }
                            log.error("[WHATSAPP-DELIVERY-FAILED] to=+{} id={} code={} title='{}' details='{}'",
                                    recipient, msgId, code, title, details);
                        } else if (!status.isBlank()) {
                            log.info("[WHATSAPP-STATUS] status={} to=+{} id={}", status, recipient, msgId);
                        }
                    }
                }
            }
        } catch (Exception ex) {
            log.debug("[WHATSAPP-WEBHOOK] Payload non parsé : {}", ex.getMessage());
        }
    }

    private static String text(Object value) {
        return value != null ? String.valueOf(value) : "";
    }

    @PostMapping("/test")
    @Operation(summary = "Envoyer un message WhatsApp de test (Super-Admin uniquement)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> testerEnvoi(
            @RequestBody TestWhatsAppRequest request,
            @RequestHeader(value = "X-User-Email", required = false) String userEmail
    ) {
        rbacService.verifierSuperAdmin(userEmail);
        if (request == null || request.telephone() == null || request.telephone().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Le numéro de téléphone destinataire est obligatoire.", "WHATSAPP_PHONE_REQUIRED"));
        }

        boolean ok;
        if (request.message() != null && !request.message().isBlank()) {
            ok = whatsAppCloudService.envoyerMessage(request.telephone(), "Njangi — Test WhatsApp", request.message());
        } else {
            ok = whatsAppCloudService.envoyerTemplateSimple(
                    request.telephone(),
                    request.template() != null && !request.template().isBlank() ? request.template() : "hello_world",
                    request.langue() != null && !request.langue().isBlank() ? request.langue() : "en_US"
            );
        }

        String msg = ok
                ? "Message WhatsApp envoyé avec succès via Meta Cloud API"
                : "Échec d'envoi WhatsApp (vérifiez WHATSAPP_ACCESS_TOKEN, WHATSAPP_PHONE_NUMBER_ID et le numéro destinataire autorisé)";
        return ResponseEntity.ok(ApiResponse.success(Map.of("envoye", ok, "actif", whatsAppCloudService.isActif()), msg));
    }
}
