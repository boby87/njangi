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
}
