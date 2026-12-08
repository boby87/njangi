package com.njangi.engagement.notification.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WhatsAppCloudServiceTest {

    @Test
    @DisplayName("Normalise les numéros Cameroun (+237 / 9 chiffres) et Diaspora (+33 / 0033) pour Meta Cloud API")
    void testNormalisationNumeros() {
        assertEquals("237699123456", WhatsAppCloudService.normaliserNumeroWhatsApp("+237 699 12 34 56"));
        assertEquals("237677001122", WhatsAppCloudService.normaliserNumeroWhatsApp("677001122"));
        assertEquals("33612345678", WhatsAppCloudService.normaliserNumeroWhatsApp("+33 6 12 34 56 78"));
        assertEquals("33612345678", WhatsAppCloudService.normaliserNumeroWhatsApp("0033612345678"));
        assertNull(WhatsAppCloudService.normaliserNumeroWhatsApp("123"));
        assertNull(WhatsAppCloudService.normaliserNumeroWhatsApp(""));
    }

    @Test
    @DisplayName("Construit les payloads conformes Meta Graph API (template OTP, rappel et texte)")
    void testConstructionPayloadsMeta() {
        Map<String, Object> otpPayload = WhatsAppCloudService.construirePayloadTemplateOtp(
                "237699123456", "njangi_otp", "fr", "482910");
        assertEquals("whatsapp", otpPayload.get("messaging_product"));
        assertEquals("237699123456", otpPayload.get("to"));
        assertEquals("template", otpPayload.get("type"));

        Map<String, Object> textPayload = WhatsAppCloudService.construirePayloadTexte(
                "237699123456", "Rappel séance Njangi");
        assertEquals("text", textPayload.get("type"));
        assertEquals("whatsapp", textPayload.get("messaging_product"));
    }

    @Test
    @DisplayName("Désactive proprement l'envoi si token ou phoneNumberId manquant")
    void testDesactiveSansCles() {
        WhatsAppCloudService service = new WhatsAppCloudService(
                "https://graph.facebook.com", "v25.0", "", "", "", "", "fr");
        assertFalse(service.isActif());
        assertFalse(service.envoyerOtp("+237699123456", "123456"));
    }

    @Test
    @DisplayName("Vérifie la signature HMAC-SHA256 X-Hub-Signature-256 des webhooks Meta")
    void testVerificationSignatureMetaWebhook() throws Exception {
        String body = "{\"object\":\"whatsapp_business_account\",\"entry\":[]}";
        String secret = "meta_test_app_secret";
        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(secret.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"));
        String sig = "sha256=" + java.util.HexFormat.of().formatHex(mac.doFinal(body.getBytes(java.nio.charset.StandardCharsets.UTF_8)));

        assertTrue(WhatsAppCloudService.verifierSignatureMeta(body, sig, secret));
        assertFalse(WhatsAppCloudService.verifierSignatureMeta(body, "sha256=deadbeef", secret));
        assertFalse(WhatsAppCloudService.verifierSignatureMeta(body, null, secret));
    }
}
