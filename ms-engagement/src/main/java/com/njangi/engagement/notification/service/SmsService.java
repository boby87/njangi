package com.njangi.engagement.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Service de messagerie mobile (F-16) :
 * - Priorité : Meta WhatsApp Cloud API si configurée (WHATSAPP_PHONE_NUMBER_ID + WHATSAPP_ACCESS_TOKEN)
 * - Fallback : journalisation structurée en environnement local / sans passerelle configurée
 */
@Service
public class SmsService {

    private static final Logger log = LoggerFactory.getLogger(SmsService.class);
    private static final Pattern OTP_CODE_PATTERN = Pattern.compile("\\b([0-9]{6})\\b");

    private final WhatsAppCloudService whatsAppCloudService;

    @Autowired
    public SmsService(WhatsAppCloudService whatsAppCloudService) {
        this.whatsAppCloudService = whatsAppCloudService;
    }

    public SmsService() {
        this(null);
    }

    public boolean envoyerSms(String telephone, String message) {
        if (telephone == null || telephone.isBlank()) {
            log.warn("[MOBILE-ECHEC] Numéro de téléphone destinataire manquant pour le message: {}", message);
            return false;
        }

        if (whatsAppCloudService != null && whatsAppCloudService.isActif()) {
            String safeMsg = message != null ? message : "";
            Matcher otpMatcher = OTP_CODE_PATTERN.matcher(safeMsg);
            String lower = safeMsg.toLowerCase(Locale.ROOT);
            boolean looksLikeOtp = lower.contains("otp")
                    || lower.contains("code")
                    || lower.contains("vérification");
            if (looksLikeOtp && otpMatcher.find()) {
                return whatsAppCloudService.envoyerOtp(telephone, otpMatcher.group(1));
            }
            if (whatsAppCloudService.isRappelActif()) {
                String[] parts = safeMsg.split("\\s*:\\s*", 2);
                if (parts.length == 2) {
                    return whatsAppCloudService.envoyerMessage(telephone, parts[0], parts[1]);
                }
                return whatsAppCloudService.envoyerMessage(telephone, "Njangi", safeMsg);
            }
            log.info("[WHATSAPP-IGNORE] Message non-OTP ignoré (WHATSAPP_REMINDER_TEMPLATE vide : rappels gérés par email uniquement)");
            return false;
        }

        String formattedPhone = formatNumero(telephone);
        log.info("[SMS-SIMULE] Destinataire: {} | Longueur: {} chars | Contenu: {}",
                formattedPhone, message != null ? message.length() : 0, message);
        return true;
    }

    private String formatNumero(String raw) {
        String cleaned = raw.replaceAll("\\s+", "");
        if (cleaned.startsWith("+")) {
            return cleaned;
        }
        if (cleaned.startsWith("237")) {
            return "+" + cleaned;
        }
        if (cleaned.length() == 9 && (cleaned.startsWith("6") || cleaned.startsWith("2"))) {
            return "+237" + cleaned;
        }
        return cleaned;
    }
}
