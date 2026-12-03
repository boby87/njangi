package com.njangi.engagement.statistique.service;

import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.njangi.engagement.statistique.dto.BilanFinancierDto;
import com.njangi.engagement.statistique.dto.StatistiqueGroupeDto;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * Export officiel des bilans financiers et statistiques de groupe en CSV (compatible Excel) et PDF (F-22).
 */
@Service
public class BilanExportService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Color BRAND_DARK = new Color(15, 23, 42);
    private static final Color BRAND_EMERALD = new Color(16, 185, 129);
    private static final Color ROW_ALT = new Color(241, 245, 249);

    private final StatistiqueService statistiqueService;

    public BilanExportService(StatistiqueService statistiqueService) {
        this.statistiqueService = statistiqueService;
    }

    public byte[] exporterCsv(UUID groupeId, UUID sessionId) {
        List<StatistiqueGroupeDto> historique = statistiqueService.findByGroupe(groupeId);
        BilanFinancierDto bilan = resolveBilan(groupeId, sessionId, historique);

        StringBuilder sb = new StringBuilder();
        // UTF-8 BOM pour ouverture directe dans Excel (accents FR préservés)
        sb.append('\uFEFF');
        sb.append("NJANGI - BILAN FINANCIER & STATISTIQUES DE GROUPE\r\n");
        sb.append("Groupe ID;").append(groupeId).append("\r\n");
        sb.append("Session ID;").append(bilan.sessionId() != null ? bilan.sessionId() : "CONSOLIDE").append("\r\n");
        sb.append("Genere le;").append(DATE_FMT.format(bilan.genereLe() != null ? bilan.genereLe() : LocalDateTime.now())).append("\r\n");
        sb.append("Sante Financiere;").append(csvSafe(bilan.statutSanteFinanciere())).append("\r\n");
        sb.append("\r\n");

        sb.append("Indicateur;Valeur;Unite\r\n");
        sb.append("Total Cotisations Collectees;").append(formatXafPlain(bilan.totalCotisationsXAF())).append(";XAF\r\n");
        sb.append("Total Pots Decaisses;").append(formatXafPlain(bilan.totalDecaissementsXAF())).append(";XAF\r\n");
        sb.append("Total Penalites Encaissees;").append(formatXafPlain(bilan.totalPenalitesXAF())).append(";XAF\r\n");
        sb.append("Solde Net en Caisse;").append(formatXafPlain(bilan.soldeGlobalXAF())).append(";XAF\r\n");
        BigDecimal cash = bilan.repartitionTresorerie() != null
                ? bilan.repartitionTresorerie().getOrDefault("CASH", BigDecimal.ZERO) : BigDecimal.ZERO;
        BigDecimal momo = bilan.repartitionTresorerie() != null
                ? bilan.repartitionTresorerie().getOrDefault("MOBILE_MONEY", BigDecimal.ZERO) : BigDecimal.ZERO;
        sb.append("Tresorerie Especes (Cash);").append(formatXafPlain(cash)).append(";XAF\r\n");
        sb.append("Tresorerie Mobile Money;").append(formatXafPlain(momo)).append(";XAF\r\n");
        sb.append("Taux de Recouvrement;").append(formatPct(bilan.tauxRecouvrement())).append(";%\r\n");
        sb.append("Taux d'Assiduite;").append(formatPct(bilan.tauxAssiduite())).append(";%\r\n");
        sb.append("Nombre de Membres;").append(bilan.nbMembres()).append(";membres\r\n");
        sb.append("Nombre de Reunions;").append(bilan.nbReunions()).append(";reunions\r\n");

        if (!historique.isEmpty()) {
            sb.append("\r\n");
            sb.append("HISTORIQUE DES SESSIONS\r\n");
            sb.append("Session ID;Collecte (XAF);Decaisse (XAF);Solde (XAF);Penalites (XAF);Cash (XAF);Mobile Money (XAF);Membres;Reunions;Recouvrement (%);Presence (%)\r\n");
            for (StatistiqueGroupeDto s : historique) {
                sb.append(s.sessionId()).append(';')
                        .append(formatXafPlain(s.totalCollecte())).append(';')
                        .append(formatXafPlain(s.totalDecaisse())).append(';')
                        .append(formatXafPlain(s.soldeCaisse())).append(';')
                        .append(formatXafPlain(s.totalPenalites())).append(';')
                        .append(formatXafPlain(s.totalCash())).append(';')
                        .append(formatXafPlain(s.totalMomo())).append(';')
                        .append(s.nbMembres()).append(';')
                        .append(s.nbReunions()).append(';')
                        .append(formatPct(s.tauxParticipation())).append(';')
                        .append(formatPct(s.tauxPresence())).append("\r\n");
            }
        }

        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] exporterPdf(UUID groupeId, UUID sessionId) {
        List<StatistiqueGroupeDto> historique = statistiqueService.findByGroupe(groupeId);
        BilanFinancierDto bilan = resolveBilan(groupeId, sessionId, historique);

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, baos);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 17, Color.WHITE);
            Font subtitleFont = FontFactory.getFont(FontFactory.HELVETICA, 10, new Color(203, 213, 225));
            Font sectionFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, BRAND_DARK);
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, BRAND_DARK);
            Font regularFont = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.DARK_GRAY);
            Font smallFont = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.GRAY);

            // Bandeau d'en-tête
            PdfPTable header = new PdfPTable(1);
            header.setWidthPercentage(100);
            PdfPCell headerCell = new PdfPCell();
            headerCell.setBackgroundColor(BRAND_DARK);
            headerCell.setPadding(16);
            headerCell.setBorder(Rectangle.NO_BORDER);
            headerCell.addElement(new Paragraph("NJANGI — BILAN FINANCIER & REPORTING", titleFont));
            headerCell.addElement(new Paragraph(
                    "Groupe : " + groupeId + "  |  Généré le : "
                            + DATE_FMT.format(bilan.genereLe() != null ? bilan.genereLe() : LocalDateTime.now()),
                    subtitleFont));
            header.addCell(headerCell);
            doc.add(header);
            doc.add(new Paragraph(" "));

            // Synthèse financière
            doc.add(new Paragraph("1. Synthèse de Trésorerie (en XAF)", sectionFont));
            doc.add(new Paragraph(" "));

            PdfPTable kpiTable = new PdfPTable(new float[]{3.2f, 2.0f});
            kpiTable.setWidthPercentage(100);
            addKpiHeader(kpiTable, "Indicateur Financier", "Montant / Valeur");

            BigDecimal cash = bilan.repartitionTresorerie() != null
                    ? bilan.repartitionTresorerie().getOrDefault("CASH", BigDecimal.ZERO) : BigDecimal.ZERO;
            BigDecimal momo = bilan.repartitionTresorerie() != null
                    ? bilan.repartitionTresorerie().getOrDefault("MOBILE_MONEY", BigDecimal.ZERO) : BigDecimal.ZERO;

            addKpiRow(kpiTable, "Total des cotisations collectées", formatXafDisplay(bilan.totalCotisationsXAF()), false, boldFont, regularFont);
            addKpiRow(kpiTable, "Total des pots et secours décaissés", formatXafDisplay(bilan.totalDecaissementsXAF()), true, boldFont, regularFont);
            addKpiRow(kpiTable, "Total des pénalités perçues", formatXafDisplay(bilan.totalPenalitesXAF()), false, boldFont, regularFont);
            addKpiRow(kpiTable, "Solde net en caisse", formatXafDisplay(bilan.soldeGlobalXAF()), true, boldFont, boldFont);
            addKpiRow(kpiTable, "Répartition — Espèces (Cash)", formatXafDisplay(cash), false, boldFont, regularFont);
            addKpiRow(kpiTable, "Répartition — Mobile Money (MTN / Orange)", formatXafDisplay(momo), true, boldFont, regularFont);
            addKpiRow(kpiTable, "Taux de recouvrement / Assiduité",
                    formatPct(bilan.tauxRecouvrement()) + " %  /  " + formatPct(bilan.tauxAssiduite()) + " %",
                    false, boldFont, regularFont);
            addKpiRow(kpiTable, "Santé financière du groupe", bilan.statutSanteFinanciere(), true, boldFont, boldFont);
            addKpiRow(kpiTable, "Membres actifs / Réunions tenues",
                    bilan.nbMembres() + " membres  /  " + bilan.nbReunions() + " réunions",
                    false, boldFont, regularFont);
            doc.add(kpiTable);

            if (!historique.isEmpty()) {
                doc.add(new Paragraph(" "));
                doc.add(new Paragraph("2. Historique des Sessions du Groupe", sectionFont));
                doc.add(new Paragraph(" "));

                PdfPTable histTable = new PdfPTable(new float[]{2.2f, 1.5f, 1.5f, 1.5f, 1.2f});
                histTable.setWidthPercentage(100);
                for (String h : List.of("Session", "Collecté", "Décaissé", "Solde Net", "Recouvr.")) {
                    PdfPCell c = new PdfPCell(new Phrase(h, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE)));
                    c.setBackgroundColor(BRAND_EMERALD);
                    c.setPadding(6);
                    histTable.addCell(c);
                }
                boolean alt = false;
                for (StatistiqueGroupeDto s : historique) {
                    Color bg = alt ? ROW_ALT : Color.WHITE;
                    addSimpleCell(histTable, s.sessionId().toString().substring(0, 8) + "...", bg, regularFont);
                    addSimpleCell(histTable, formatXafDisplay(s.totalCollecte()), bg, regularFont);
                    addSimpleCell(histTable, formatXafDisplay(s.totalDecaisse()), bg, regularFont);
                    addSimpleCell(histTable, formatXafDisplay(s.soldeCaisse()), bg, boldFont);
                    addSimpleCell(histTable, formatPct(s.tauxParticipation()) + " %", bg, regularFont);
                    alt = !alt;
                }
                doc.add(histTable);
            }

            // Empreinte d'intégrité SHA-256
            String fingerprint = sha256(groupeId + "|" + bilan.soldeGlobalXAF() + "|" + bilan.totalCotisationsXAF() + "|" + bilan.genereLe());
            doc.add(new Paragraph(" "));
            Paragraph footer = new Paragraph(
                    "Document certifié par Njangi Platform · Empreinte SHA-256 : " + fingerprint,
                    smallFont);
            footer.setAlignment(Element.ALIGN_CENTER);
            doc.add(footer);

            doc.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Erreur lors de la génération du bilan PDF : " + ex.getMessage(), ex);
        }
    }

    private BilanFinancierDto resolveBilan(UUID groupeId, UUID sessionId, List<StatistiqueGroupeDto> historique) {
        if (sessionId != null) {
            return statistiqueService.genererBilanFinancier(groupeId, sessionId);
        }
        if (!historique.isEmpty()) {
            return statistiqueService.genererBilanFinancier(groupeId, historique.get(0).sessionId());
        }
        return new BilanFinancierDto(
                groupeId,
                null,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                java.util.Map.of("CASH", BigDecimal.ZERO, "MOBILE_MONEY", BigDecimal.ZERO),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                "EN_ATTENTE",
                0,
                0,
                LocalDateTime.now()
        );
    }

    private void addKpiHeader(PdfPTable table, String col1, String col2) {
        Font f = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE);
        for (String h : List.of(col1, col2)) {
            PdfPCell cell = new PdfPCell(new Phrase(h, f));
            cell.setBackgroundColor(BRAND_EMERALD);
            cell.setPadding(7);
            table.addCell(cell);
        }
    }

    private void addKpiRow(PdfPTable table, String label, String value, boolean alt, Font labelFont, Font valueFont) {
        Color bg = alt ? ROW_ALT : Color.WHITE;
        PdfPCell c1 = new PdfPCell(new Phrase(label, labelFont));
        c1.setBackgroundColor(bg);
        c1.setPadding(6);
        PdfPCell c2 = new PdfPCell(new Phrase(value, valueFont));
        c2.setBackgroundColor(bg);
        c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
        c2.setPadding(6);
        table.addCell(c1);
        table.addCell(c2);
    }

    private void addSimpleCell(PdfPTable table, String text, Color bg, Font font) {
        PdfPCell c = new PdfPCell(new Phrase(text, font));
        c.setBackgroundColor(bg);
        c.setPadding(5);
        table.addCell(c);
    }

    private static String formatXafPlain(BigDecimal val) {
        if (val == null) return "0";
        return val.setScale(0, RoundingMode.HALF_UP).toPlainString();
    }

    private static String formatXafDisplay(BigDecimal val) {
        long amount = val != null ? val.setScale(0, RoundingMode.HALF_UP).longValue() : 0L;
        return String.format("%,d XAF", amount).replace(',', ' ');
    }

    private static String formatPct(BigDecimal val) {
        if (val == null) return "0";
        return val.setScale(1, RoundingMode.HALF_UP).toPlainString();
    }

    private static String csvSafe(String s) {
        return s != null ? s.replace(";", ",").replace("\n", " ") : "";
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            return "N/A";
        }
    }
}
