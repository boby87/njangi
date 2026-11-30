package com.njangi.engagement.notification.service;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;
    private final String smtpHost;
    private final String fromAddress;
    private final String fromName;

    @Autowired
    public EmailService(
            @Autowired(required = false) JavaMailSender mailSender,
            @Value("${spring.mail.host:}") String smtpHost,
            @Value("${njangi.mail.from:no-reply@njangi.cm}") String fromAddress,
            @Value("${njangi.mail.from-name:Plateforme Njangi}") String fromName
    ) {
        this.mailSender = mailSender;
        this.smtpHost = smtpHost;
        this.fromAddress = fromAddress;
        this.fromName = fromName;
    }

    public EmailService(JavaMailSender mailSender) {
        this(mailSender, mailSender != null ? "smtp.configured" : "", "no-reply@njangi.cm", "Plateforme Njangi");
    }

    public boolean envoyerEmail(String destinataireEmail, String sujet, String contenu) {
        return envoyerEmailHtml(destinataireEmail, sujet, contenu, construireTemplateHtml(sujet, contenu));
    }

    public boolean envoyerEmailHtml(String destinataireEmail, String sujet, String contenuTexte, String contenuHtml) {
        if (destinataireEmail == null || destinataireEmail.isBlank()) {
            log.warn("Tentative d'envoi d'email sans adresse destinataire — ignoré");
            return false;
        }

        if (mailSender == null || smtpHost == null || smtpHost.isBlank()) {
            log.info("[EMAIL-SIMULATION (SMTP_HOST non configuré)] À: {} | Sujet: {} | Contenu: {}",
                    destinataireEmail, sujet, contenuTexte);
            return true;
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());
            if (fromName != null && !fromName.isBlank()) {
                helper.setFrom(fromAddress, fromName);
            } else {
                helper.setFrom(fromAddress);
            }
            helper.setTo(destinataireEmail);
            helper.setSubject(sujet);
            helper.setText(contenuTexte, contenuHtml);

            mailSender.send(mimeMessage);
            log.info("Email envoyé avec succès via SMTP ({}) à : {}", smtpHost, destinataireEmail);
            return true;
        } catch (Exception e) {
            log.warn("Impossible d'envoyer l'email via SMTP ({}) à {} : {}", smtpHost, destinataireEmail, e.getMessage());
            return false;
        }
    }

    private String construireTemplateHtml(String sujet, String contenu) {
        String safeSujet = escapeHtml(sujet);
        String safeContenu = escapeHtml(contenu).replace("\n", "<br/>");
        return """
                <!DOCTYPE html>
                <html lang="fr">
                <head><meta charset="UTF-8" /></head>
                <body style="margin:0;padding:24px;background-color:#0f172a;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#f8fafc;">
                  <div style="max-width:540px;margin:0 auto;background-color:#1e293b;border:1px solid #334155;border-radius:16px;overflow:hidden;">
                    <div style="background:linear-gradient(135deg,#059669,#d97706);padding:20px 24px;">
                      <h1 style="margin:0;font-size:20px;color:#ffffff;letter-spacing:0.5px;">Plateforme Njangi</h1>
                      <p style="margin:4px 0 0;font-size:12px;color:#ecfdf5;">Gouvernance communautaire &amp; tontine camerounaise</p>
                    </div>
                    <div style="padding:24px;">
                      <h2 style="margin:0 0 12px;font-size:17px;color:#34d399;">%s</h2>
                      <p style="margin:0;font-size:14px;line-height:1.6;color:#e2e8f0;">%s</p>
                    </div>
                    <div style="padding:14px 24px;background-color:#0f172a;border-top:1px solid #334155;font-size:11px;color:#94a3b8;">
                      Cet email a été envoyé automatiquement par Njangi. Ne partagez jamais vos codes de vérification.
                    </div>
                  </div>
                </body>
                </html>
                """.formatted(safeSujet, safeContenu);
    }

    private String escapeHtml(String input) {
        if (input == null) {
            return "";
        }
        return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
