package com.njangi.finances.secours.service;

import com.lowagie.text.Document;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.njangi.finances.exception.BusinessException;
import com.njangi.finances.secours.dto.AideSecoursDtos.AideSecoursDto;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Locale;

@Service
public class AideSecoursPdfService {

    private static final Color EMERALD_DARK = new Color(6, 95, 70);
    private static final Color SLATE_DARK = new Color(15, 23, 42);
    private static final Color SLATE_MUTED = new Color(100, 116, 139);
    private static final Color BG_LIGHT = new Color(241, 245, 249);
    private static final Color BORDER_LIGHT = new Color(203, 213, 225);
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public byte[] genererBonDecaissementPdf(AideSecoursDto aide) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 42, 42, 42, 42);
            PdfWriter.getInstance(document, out);
            document.open();

            PdfPTable header = new PdfPTable(1);
            header.setWidthPercentage(100);
            PdfPCell headerCell = new PdfPCell();
            headerCell.setBackgroundColor(EMERALD_DARK);
            headerCell.setPadding(16);
            headerCell.setBorder(Rectangle.NO_BORDER);

            Font titleFont = new Font(Font.HELVETICA, 17, Font.BOLD, Color.WHITE);
            Font subtitleFont = new Font(Font.HELVETICA, 10, Font.NORMAL, new Color(209, 250, 229));

            headerCell.addElement(new Paragraph("PLATEFORME NJANGI — BON DE DÉCAISSEMENT SECOURS", titleFont));
            headerCell.addElement(new Paragraph("Caisse de Solidarité & Secours • Justificatif officiel certifié SHA-256", subtitleFont));
            header.addCell(headerCell);
            document.add(header);

            document.add(new Paragraph(" "));

            BigDecimal montant = aide.montantAccordeXaf() != null ? aide.montantAccordeXaf() : aide.montantDemandeXaf();
            NumberFormat nf = NumberFormat.getIntegerInstance(Locale.FRANCE);
            String montantFormate = nf.format(montant != null ? montant.longValue() : 0L) + " XAF";

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{36f, 64f});

            ajouterLigne(table, "Référence du bon", aide.referenceVersement() != null ? aide.referenceVersement() : aide.id().toString().substring(0, 8).toUpperCase(Locale.ROOT));
            ajouterLigne(table, "Statut", aide.statut().name());
            ajouterLigne(table, "Bénéficiaire", aide.beneficiaireNom());
            ajouterLigne(table, "Type d'événement", aide.typeEvenementLibelle());
            ajouterLigne(table, "Montant décaissé", montantFormate);
            ajouterLigne(table, "Mode de versement", aide.modeVersement() != null ? aide.modeVersement() : "Non renseigné");
            ajouterLigne(table, "Date de l'événement", aide.dateEvenement() != null ? aide.dateEvenement().toString() : "—");
            ajouterLigne(table, "Date de versement", aide.dateVersement() != null ? aide.dateVersement().format(DATE_TIME_FMT) : "En attente");
            if (aide.description() != null && !aide.description().isBlank()) {
                ajouterLigne(table, "Description / Circonstances", aide.description());
            }
            if (aide.motifDecision() != null && !aide.motifDecision().isBlank()) {
                ajouterLigne(table, "Note du Bureau", aide.motifDecision());
            }
            document.add(table);

            document.add(new Paragraph(" "));
            String empreinte = calculerEmpreinte(aide, montant);
            Font footFont = new Font(Font.HELVETICA, 8, Font.NORMAL, SLATE_MUTED);
            document.add(new Paragraph("Empreinte d'authenticité SHA-256 : " + empreinte, footFont));
            document.add(new Paragraph("Document généré par la plateforme Njangi (ms-finances) — Conservation recommandée par le Trésorier et le Bénéficiaire.", footFont));

            document.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new BusinessException("Impossible de générer le reçu PDF de décaissement secours : " + ex.getMessage());
        }
    }

    private void ajouterLigne(PdfPTable table, String label, String valeur) {
        Font labelFont = new Font(Font.HELVETICA, 10, Font.BOLD, SLATE_MUTED);
        Font valFont = new Font(Font.HELVETICA, 10, Font.NORMAL, SLATE_DARK);

        PdfPCell c1 = new PdfPCell(new Phrase(label, labelFont));
        c1.setBackgroundColor(BG_LIGHT);
        c1.setBorderColor(BORDER_LIGHT);
        c1.setPadding(8);

        PdfPCell c2 = new PdfPCell(new Phrase(valeur != null ? valeur : "—", valFont));
        c2.setBorderColor(BORDER_LIGHT);
        c2.setPadding(8);

        table.addCell(c1);
        table.addCell(c2);
    }

    private String calculerEmpreinte(AideSecoursDto aide, BigDecimal montant) throws Exception {
        String raw = aide.id() + "|" + aide.groupeId() + "|" + aide.beneficiaireId() + "|" + aide.typeEvenement() + "|" + montant + "|" + aide.statut();
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
    }
}
