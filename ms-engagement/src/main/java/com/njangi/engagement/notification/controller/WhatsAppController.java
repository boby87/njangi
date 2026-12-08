package com.njangi.engagement.notification.controller;

import com.njangi.engagement.common.ApiResponse;
import com.njangi.engagement.notification.service.WhatsAppCloudService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications/whatsapp")
@Tag(name = "WhatsApp Cloud API", description = "Statut et test d'envoi de notifications & OTP via Meta WhatsApp Cloud API (F-16)")
public class WhatsAppController {

    private final WhatsAppCloudService whatsAppCloudService;

    public WhatsAppController(WhatsAppCloudService whatsAppCloudService) {
        this.whatsAppCloudService = whatsAppCloudService;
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
                "otpTemplateConfigure", !whatsAppCloudService.getOtpTemplate().isBlank(),
                "rappelTemplateConfigure", !whatsAppCloudService.getReminderTemplate().isBlank()
        )));
    }

    @PostMapping("/test")
    @Operation(summary = "Envoyer un message WhatsApp de test (template hello_world ou texte libre)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> testerEnvoi(
            @RequestBody TestWhatsAppRequest request
    ) {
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
