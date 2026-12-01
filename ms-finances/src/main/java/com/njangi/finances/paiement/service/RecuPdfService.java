package com.njangi.finances.paiement.service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.njangi.finances.exception.BusinessException;
import com.njangi.finances.paiement.dto.PaiementDto;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Génération de reçus de paiement PDF certifiés (F-07d) avec empreinte SHA-256 anti-falsification.
 */
@Service
public class RecuPdfService {

    private static final Color EMERALD_DARK = new Color(6, 95, 70);
    private static final Color SLATE_DARK = new Color(15, 23, 42);
    private static final Color SLATE_MUTED = new Color(100, 116, 139);
    private static final Color BG_LIGHT = new Color(241, 245, 249);
    private static final Color BORDER_LIGHT = new Color(203, 213, 225);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public byte[] genererRecuPdf(PaiementDto paiement) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 42, 42, 42, 42);
            PdfWriter.getInstance(document, out);
            document.open();

            // 1. Bandeau d'en-tête Njangi
            PdfPTable header = new PdfPTable(1);
            header.setWidthPercentage(100);
            PdfPCell headerCell = new PdfPCell();
            headerCell.setBackgroundColor(EMERALD_DARK);
            headerCell.setPadding(16);
            headerCell.setBorder(Rectangle.NO_BORDER);

            Font titleFont = new Font(Font.HELVETICA, 18, Font.BOLD, Color.WHITE);
            Font subtitleFont = new Font(Font.HELVETICA, 10, Font.NORMAL, new Color(209, 250, 229));

            Paragraph title = new Paragraph("PLATEFORME NJANGI — REÇU DE PAIEMENT CERTIFIÉ", titleFont);
            Paragraph subtitle = new Paragraph("Gouvernance communautaire & tontine camerounaise • Quittance officielle XAF", subtitleFont);
            subtitle.setSpacingBefore(4);
            headerCell.addElement(title);
            headerCell.addElement(subtitle);
            header.addCell(headerCell);
            header.setSpacingAfter(18);
            document.add(header);

            // 2. Encadré Montant & Statut
            PdfPTable hero = new PdfPTable(2);
            hero.setWidthPercentage(100);
            hero.setWidths(new float[]{60f, 40f});
            hero.setSpacingAfter(16);

            Font labelFont = new Font(Font.HELVETICA, 9, Font.BOLD, SLATE_MUTED);
            Font amountFont = new Font(Font.HELVETICA, 22, Font.BOLD, EMERALD_DARK);
            Font valueFont = new Font(Font.HELVETICA, 11, Font.BOLD, SLATE_DARK);

            PdfPCell montantCell = new PdfPCell();
            montantCell.setBackgroundColor(BG_LIGHT);
            montantCell.setBorderColor(BORDER_LIGHT);
            montantCell.setPadding(12);
            montantCell.addElement(new Paragraph("MONTANT ENCAISSÉ", labelFont));
            Paragraph montantP = new Paragraph(formaterXaf(paiement.montant()), amountFont);
            montantP.setSpacingBefore(4);
            montantCell.addElement(montantP);
            hero.addCell(montantCell);

            PdfPCell statutCell = new PdfPCell();
            statutCell.setBackgroundColor(BG_LIGHT);
            statutCell.setBorderColor(BORDER_LIGHT);
            statutCell.setPadding(12);
            statutCell.addElement(new Paragraph("STATUT & RÉFÉRENCE", labelFont));
            Paragraph statutP = new Paragraph(String.valueOf(paiement.statut()), valueFont);
            statutP.setSpacingBefore(4);
            statutCell.addElement(statutP);
            Paragraph refP = new Paragraph("Réf : " + safe(paiement.reference()), new Font(Font.COURIER, 10, Font.BOLD, SLATE_DARK));
            refP.setSpacingBefore(4);
            statutCell.addElement(refP);
            hero.addCell(statutCell);
            document.add(hero);

            // 3. Détails complets du règlement
            PdfPTable details = new PdfPTable(2);
            details.setWidthPercentage(100);
            details.setWidths(new float[]{38f, 62f});
            details.setSpacingAfter(18);

            ajouterLigne(details, "Identifiant paiement", safe(paiement.id()));
            ajouterLigne(details, "Canal de règlement", libelleMode(paiement.modePaiement() != null ? paiement.modePaiement().name() : null));
            ajouterLigne(details, "Opérateur / Compte", safe(paiement.operateur()));
            ajouterLigne(details, "Téléphone Mobile Money", safe(paiement.numeroTelephone()));
            ajouterLigne(details, "Date d'enregistrement", formaterDate(paiement.datePaiement() != null ? paiement.datePaiement() : paiement.createdAt()));
            ajouterLigne(details, "Date de validation", formaterDate(paiement.dateValidation()));
            ajouterLigne(details, "Identifiant Membre", safe(paiement.membreId()));
            ajouterLigne(details, "Identifiant Groupe", safe(paiement.groupeId()));
            ajouterLigne(details, "Identifiant Cotisation", safe(paiement.cotisationId()));
            ajouterLigne(details, "Validé par (Trésorier)", safe(paiement.validePar()));
            ajouterLigne(details, "Clé d'idempotence", safe(paiement.cleIdempotence()));
            ajouterLigne(details, "Observations", safe(paiement.commentaire()));
            document.add(details);

            // 4. Certification SHA-256 anti-falsification
            String empreinte = calculerEmpreinteSha256(paiement);
            PdfPTable certBox = new PdfPTable(1);
            certBox.setWidthPercentage(100);
            PdfPCell certCell = new PdfPCell();
            certCell.setBackgroundColor(new Color(236, 253, 245));
            certCell.setBorderColor(EMERALD_DARK);
            certCell.setPadding(12);
            certCell.addElement(new Paragraph("EMPREINTE DE CERTIFICATION IMMUABLE (SHA-256)", labelFont));
            Paragraph hashP = new Paragraph(empreinte, new Font(Font.COURIER, 9, Font.BOLD, SLATE_DARK));
            hashP.setSpacingBefore(4);
            certCell.addElement(hashP);
            Paragraph footerNote = new Paragraph(
                    "Document généré électroniquement le " + LocalDateTime.now().format(DATE_FMT)
                            + " par la Plateforme Njangi. Fait foi pour la comptabilité de la tontine.",
                    new Font(Font.HELVETICA, 8, Font.ITALIC, SLATE_MUTED)
            );
            footerNote.setSpacingBefore(6);
            certCell.addElement(footerNote);
            certBox.addCell(certCell);
            document.add(certBox);

            document.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new BusinessException("Impossible de générer le reçu PDF : " + ex.getMessage());
        }
    }

    private void ajouterLigne(PdfPTable table, String label, String valeur) {
        Font kFont = new Font(Font.HELVETICA, 9, Font.BOLD, SLATE_MUTED);
        Font vFont = new Font(Font.HELVETICA, 10, Font.NORMAL, SLATE_DARK);

        PdfPCell kCell = new PdfPCell(new Phrase(label, kFont));
        kCell.setBorderColor(BORDER_LIGHT);
        kCell.setBackgroundColor(BG_LIGHT);
        kCell.setPadding(8);
        kCell.setVerticalAlignment(Element.ALIGN_MIDDLE);

        PdfPCell vCell = new PdfPCell(new Phrase(valeur, vFont));
        vCell.setBorderColor(BORDER_LIGHT);
        vCell.setPadding(8);
        vCell.setVerticalAlignment(Element.ALIGN_MIDDLE);

        table.addCell(kCell);
        table.addCell(vCell);
    }

    private String formaterXaf(BigDecimal montant) {
        if (montant == null) {
            return "0 XAF";
        }
        long entier = montant.setScale(0, RoundingMode.HALF_UP).longValue();
        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.FRANCE);
        return nf.format(entier).replace('\u202F', ' ').replace('\u00A0', ' ') + " XAF";
    }

    private String formaterDate(LocalDateTime date) {
        return date != null ? date.format(DATE_FMT) : "—";
    }

    private String libelleMode(String mode) {
        if (mode == null) {
            return "—";
        }
        return switch (mode) {
            case "CASH" -> "Espèces (Cash avec reçu signé)";
            case "MTN_MOMO" -> "MTN Mobile Money (MoMo)";
            case "ORANGE_MONEY" -> "Orange Money";
            default -> mode;
        };
    }

    private String safe(Object val) {
        if (val == null) {
            return "—";
        }
        String s = val.toString().trim();
        return s.isEmpty() ? "—" : s;
    }

    private String calculerEmpreinteSha256(PaiementDto p) throws Exception {
        String source = safe(p.id()) + "|" + safe(p.reference()) + "|" + safe(p.montant())
                + "|" + safe(p.membreId()) + "|" + safe(p.groupeId())
                + "|" + safe(p.cleIdempotence()) + "|" + safe(p.statut());
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(source.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().withUpperCase().formatHex(hash);
    }
}
