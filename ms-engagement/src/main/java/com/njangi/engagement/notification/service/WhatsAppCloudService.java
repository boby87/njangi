package com.njangi.engagement.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Adaptateur officiel Meta WhatsApp Cloud API (F-16) pour l'envoi des OTP (+237 & Diaspora)
 * et des rappels automatiques (J-3 séances, J+2 cotisations en retard).
 */
@Service
public class WhatsAppCloudService {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppCloudService.class);

    private final RestClient restClient;
    private final String apiVersion;
    private final String phoneNumberId;
    private final String accessToken;
    private final String otpTemplate;
    private final String reminderTemplate;
    private final String defaultLanguage;

    @Autowired
    public WhatsAppCloudService(
            @Value("${njangi.whatsapp.graph-base-url:https://graph.facebook.com}") String graphBaseUrl,
            @Value("${njangi.whatsapp.api-version:v25.0}") String apiVersion,
            @Value("${njangi.whatsapp.phone-number-id:}") String phoneNumberId,
            @Value("${njangi.whatsapp.access-token:}") String accessToken,
            @Value("${njangi.whatsapp.otp-template:}") String otpTemplate,
            @Value("${njangi.whatsapp.reminder-template:}") String reminderTemplate,
            @Value("${njangi.whatsapp.language:fr}") String defaultLanguage
    ) {
        this.restClient = RestClient.builder().baseUrl(graphBaseUrl).build();
        this.apiVersion = apiVersion != null && !apiVersion.isBlank() ? apiVersion.trim() : "v25.0";
        this.phoneNumberId = phoneNumberId != null ? phoneNumberId.trim() : "";
        this.accessToken = accessToken != null ? accessToken.trim() : "";
        this.otpTemplate = otpTemplate != null ? otpTemplate.trim() : "";
        this.reminderTemplate = reminderTemplate != null ? reminderTemplate.trim() : "";
        this.defaultLanguage = defaultLanguage != null && !defaultLanguage.isBlank() ? defaultLanguage.trim() : "fr";
    }

    public boolean isActif() {
        return !phoneNumberId.isBlank() && !accessToken.isBlank();
    }

    public boolean isRappelActif() {
        return isActif() && !reminderTemplate.isBlank();
    }

    public String getApiVersion() {
        return apiVersion;
    }

    public String getOtpTemplate() {
        return otpTemplate;
    }

    public String getReminderTemplate() {
        return reminderTemplate;
    }

    /**
     * Envoie un code OTP par WhatsApp : utilise le template Authentication Meta si configuré,
     * sinon un message texte clair (compatible mode test / fenêtre de session active).
     */
    public boolean envoyerOtp(String telephone, String codeOtp) {
        String to = normaliserNumeroWhatsApp(telephone);
        if (to == null) {
            log.warn("[WHATSAPP-ECHEC] Numéro invalide pour OTP : {}", telephone);
            return false;
        }
        if (!isActif()) {
            log.info("[WHATSAPP-SIMULE] OTP vers +{} (WHATSAPP_ACCESS_TOKEN ou WHATSAPP_PHONE_NUMBER_ID absent)", to);
            return false;
        }

        Map<String, Object> payload = !otpTemplate.isBlank()
                ? construirePayloadTemplateOtp(to, otpTemplate, defaultLanguage, codeOtp)
                : construirePayloadTexte(to,
                        "Njangi — Votre code de vérification est : *" + codeOtp + "*.\nValable 5 minutes. Ne le partagez jamais.");

        return executerEnvoi(payload, to, "OTP");
    }

    /**
     * Envoie un rappel ou une notification texte par WhatsApp (template Utility si configuré, sinon texte).
     */
    public boolean envoyerMessage(String telephone, String titre, String contenu) {
        String to = normaliserNumeroWhatsApp(telephone);
        if (to == null) {
            log.warn("[WHATSAPP-ECHEC] Numéro invalide pour notification : {}", telephone);
            return false;
        }
        if (!isActif()) {
            log.info("[WHATSAPP-SIMULE] Message vers +{} (WhatsApp Cloud API non configurée)", to);
            return false;
        }

        Map<String, Object> payload = !reminderTemplate.isBlank()
                ? construirePayloadTemplateRappel(to, reminderTemplate, defaultLanguage, titre, contenu)
                : construirePayloadTexte(to, (titre != null && !titre.isBlank() ? "*" + titre + "*\n" : "") + contenu);

        return executerEnvoi(payload, to, "MESSAGE");
    }

    /**
     * Envoie un template simple sans paramètres (ex. "hello_world" en en_US pour valider la configuration Meta).
     */
    public boolean envoyerTemplateSimple(String telephone, String templateName, String languageCode) {
        String to = normaliserNumeroWhatsApp(telephone);
        if (to == null || !isActif()) {
            return false;
        }
        String tpl = (templateName == null || templateName.isBlank()) ? "hello_world" : templateName.trim();
        String lang = (languageCode == null || languageCode.isBlank()) ? "en_US" : languageCode.trim();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("messaging_product", "whatsapp");
        payload.put("to", to);
        payload.put("type", "template");
        payload.put("template", Map.of(
                "name", tpl,
                "language", Map.of("code", lang)
        ));
        return executerEnvoi(payload, to, "TEMPLATE:" + tpl);
    }

    static Map<String, Object> construirePayloadTemplateOtp(String to, String templateName, String langCode, String codeOtp) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("messaging_product", "whatsapp");
        payload.put("to", to);
        payload.put("type", "template");
        payload.put("template", Map.of(
                "name", templateName,
                "language", Map.of("code", langCode),
                "components", List.of(
                        Map.of(
                                "type", "body",
                                "parameters", List.of(Map.of("type", "text", "text", codeOtp))
                        ),
                        Map.of(
                                "type", "button",
                                "sub_type", "url",
                                "index", "0",
                                "parameters", List.of(Map.of("type", "text", "text", codeOtp))
                        )
                )
        ));
        return payload;
    }

    static Map<String, Object> construirePayloadTemplateRappel(
            String to, String templateName, String langCode, String titre, String contenu) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("messaging_product", "whatsapp");
        payload.put("to", to);
        payload.put("type", "template");
        payload.put("template", Map.of(
                "name", templateName,
                "language", Map.of("code", langCode),
                "components", List.of(
                        Map.of(
                                "type", "body",
                                "parameters", List.of(
                                        Map.of("type", "text", "text", titre != null ? titre : "Njangi"),
                                        Map.of("type", "text", "text", contenu != null ? contenu : "")
                                )
                        )
                )
        ));
        return payload;
    }

    static Map<String, Object> construirePayloadTexte(String to, String body) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("messaging_product", "whatsapp");
        payload.put("recipient_type", "individual");
        payload.put("to", to);
        payload.put("type", "text");
        payload.put("text", Map.of("preview_url", false, "body", body));
        return payload;
    }

    /**
     * Normalise un numéro de téléphone vers le format chiffres uniquement attendu par Meta WhatsApp Cloud API
     * (ex. "+237 699 12 34 56" -> "237699123456", "699123456" -> "237699123456", "+33 6 12 34 56 78" -> "33612345678").
     */
    public static String normaliserNumeroWhatsApp(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.startsWith("00") && digits.length() > 8) {
            digits = digits.substring(2);
        }
        if (digits.length() == 9 && (digits.startsWith("6") || digits.startsWith("2"))) {
            digits = "237" + digits;
        }
        if (digits.length() < 8 || digits.length() > 15) {
            return null;
        }
        return digits;
    }

    public static boolean verifierSignatureMeta(String rawPayload, String signatureHeader, String appSecret) {
        if (rawPayload == null || signatureHeader == null || appSecret == null || appSecret.isBlank()) {
            return false;
        }
        if (!signatureHeader.startsWith("sha256=")) {
            return false;
        }
        String receivedHex = signatureHeader.substring("sha256=".length()).trim().toLowerCase(Locale.ROOT);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expectedHex = HexFormat.of().formatHex(mac.doFinal(rawPayload.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(
                    expectedHex.getBytes(StandardCharsets.UTF_8),
                    receivedHex.getBytes(StandardCharsets.UTF_8)
            );
        } catch (GeneralSecurityException ex) {
            return false;
        }
    }

    private boolean executerEnvoi(Map<String, Object> payload, String to, String contexte) {
        try {
            restClient.post()
                    .uri("/{version}/{phoneId}/messages", apiVersion, phoneNumberId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
            log.info("[WHATSAPP-ENVOYE] {} livré via Meta Cloud API ({}) vers +{}", contexte, apiVersion, to);
            return true;
        } catch (Exception ex) {
            log.error("[WHATSAPP-ERREUR] Échec envoi {} vers +{} : {}", contexte, to, ex.getMessage());
            return false;
        }
    }
}
