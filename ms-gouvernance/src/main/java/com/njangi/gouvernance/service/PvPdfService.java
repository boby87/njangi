package com.njangi.gouvernance.service;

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
import com.njangi.gouvernance.dto.GroupeDto;
import com.njangi.gouvernance.dto.PresenceDto;
import com.njangi.gouvernance.dto.QuorumDto;
import com.njangi.gouvernance.dto.ReunionDto;
import com.njangi.gouvernance.exception.BusinessException;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Génération des Procès-Verbaux (PV) officiels de séance au format PDF (F-13).
 */
@Service
public class PvPdfService {

    private static final Color EMERALD_DARK = new Color(6, 95, 70);
    private static final Color SLATE_DARK = new Color(15, 23, 42);
    private static final Color SLATE_MUTED = new Color(100, 116, 139);
    private static final Color BG_LIGHT = new Color(241, 245, 249);
    private static final Color BORDER_LIGHT = new Color(203, 213, 225);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public byte[] genererPvPdf(ReunionDto reunion, GroupeDto groupe, QuorumDto quorum, List<PresenceDto> presences) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 42, 42, 42, 42);
            PdfWriter.getInstance(document, out);
            document.open();

            // 1. En-tête officiel
            PdfPTable header = new PdfPTable(1);
            header.setWidthPercentage(100);
            PdfPCell hCell = new PdfPCell();
            hCell.setBackgroundColor(EMERALD_DARK);
            hCell.setBorder(Rectangle.NO_BORDER);
            hCell.setPadding(16);

            Font titleFont = new Font(Font.HELVETICA, 17, Font.BOLD, Color.WHITE);
            Font subFont = new Font(Font.HELVETICA, 10, Font.NORMAL, new Color(209, 250, 229));

            String nomGroupe = groupe != null && groupe.nom() != null ? groupe.nom() : "Tontine Njangi";
            hCell.addElement(new Paragraph("PROCÈS-VERBAL DE RÉUNION — " + nomGroupe.toUpperCase(), titleFont));
            Paragraph sub = new Paragraph(
                    "Séance : " + safe(reunion.titre()) + " • Statut : " + safe(reunion.statut()),
                    subFont
            );
            sub.setSpacingBefore(4);
            hCell.addElement(sub);
            header.addCell(hCell);
            header.setSpacingAfter(14);
            document.add(header);

            // 2. Informations générales de la séance
            PdfPTable meta = new PdfPTable(2);
            meta.setWidthPercentage(100);
            meta.setWidths(new float[]{35f, 65f});
            meta.setSpacingAfter(14);

            ajouterLigne(meta, "Tontine / Groupe", nomGroupe);
            ajouterLigne(meta, "Date et heure", reunion.dateReunion() != null ? reunion.dateReunion().format(DATE_FMT) : "—");
            ajouterLigne(meta, "Lieu / Siège", safe(reunion.lieuReunion()) + (reunion.typeSiege() != null ? " (" + reunion.typeSiege() + ")" : ""));
            ajouterLigne(meta, "Identifiant séance", safe(reunion.id()));
            document.add(meta);

            // 3. Quorum & Statistiques d'émargement
            if (quorum != null) {
                ajouterTitreSection(document, "1. Quorum & Assiduité");
                PdfPTable qTable = new PdfPTable(5);
                qTable.setWidthPercentage(100);
                qTable.setSpacingAfter(14);

                ajouterKpi(qTable, "Émargés", String.valueOf(quorum.totalEnregistres()));
                ajouterKpi(qTable, "Présents", String.valueOf(quorum.presents()));
                ajouterKpi(qTable, "Retards", String.valueOf(quorum.retards()));
                ajouterKpi(qTable, "Absents / Excusés", quorum.absents() + " / " + quorum.excuses());
                ajouterKpi(qTable, "Quorum", String.format("%.0f%% (%s)",
                        quorum.tauxPresencePourcent(), quorum.quorumAtteint() ? "ATTEINT" : "NON ATTEINT"));
                document.add(qTable);
            }

            // 4. Ordre du Jour
            ajouterTitreSection(document, "2. Ordre du Jour");
            Paragraph ordreP = new Paragraph(
                    reunion.ordreJour() != null && !reunion.ordreJour().isBlank()
                            ? reunion.ordreJour()
                            : "Aucun ordre du jour détaillé renseigné.",
                    new Font(Font.HELVETICA, 10, Font.NORMAL, SLATE_DARK)
            );
            ordreP.setSpacingAfter(14);
            document.add(ordreP);

            // 5. Compte-Rendu / Décisions
            ajouterTitreSection(document, "3. Compte-Rendu Officiel & Décisions");
            PdfPTable pvBox = new PdfPTable(1);
            pvBox.setWidthPercentage(100);
            pvBox.setSpacingAfter(14);
            PdfPCell pvCell = new PdfPCell(new Phrase(
                    reunion.compteRendu() != null && !reunion.compteRendu().isBlank()
                            ? reunion.compteRendu()
                            : "Procès-verbal en cours de rédaction par le Secrétaire.",
                    new Font(Font.HELVETICA, 10, Font.NORMAL, SLATE_DARK)
            ));
            pvCell.setBackgroundColor(BG_LIGHT);
            pvCell.setBorderColor(BORDER_LIGHT);
            pvCell.setPadding(12);
            pvBox.addCell(pvCell);
            document.add(pvBox);

            // 6. Feuille d'émargement
            if (presences != null && !presences.isEmpty()) {
                ajouterTitreSection(document, "4. Feuille d'Émargement (" + presences.size() + " membres)");
                PdfPTable pTable = new PdfPTable(4);
                pTable.setWidthPercentage(100);
                pTable.setWidths(new float[]{36f, 18f, 22f, 24f});
                pTable.setSpacingAfter(16);

                ajouterEnTeteTableau(pTable, "Identifiant Membre", "Statut", "Heure d'arrivée", "Procuration / Note");
                for (PresenceDto p : presences) {
                    ajouterCelluleTableau(pTable, safe(p.membreId()));
                    ajouterCelluleTableau(pTable, safe(p.statut()));
                    ajouterCelluleTableau(pTable, p.heureArrivee() != null ? p.heureArrivee().format(DATE_FMT) : "—");
                    String note;
                    if (Boolean.TRUE.equals(p.procuration())) {
                        String mandataireShort = p.mandataireId() != null
                                ? p.mandataireId().toString().substring(0, 8)
                                : "désigné";
                        String justif = p.justification() != null && !p.justification().isBlank()
                                ? " (" + p.justification() + ")"
                                : "";
                        note = "Procuration -> " + mandataireShort + justif;
                    } else {
                        note = safe(p.justification());
                    }
                    ajouterCelluleTableau(pTable, note);
                }
                document.add(pTable);
            }

            // 7. Bloc Signatures
            ajouterTitreSection(document, "Signatures du Bureau de Séance");
            PdfPTable sigTable = new PdfPTable(3);
            sigTable.setWidthPercentage(100);
            sigTable.setSpacingAfter(10);
            ajouterBlocSignature(sigTable, "Le Président de séance");
            ajouterBlocSignature(sigTable, "Le Secrétaire de séance");
            ajouterBlocSignature(sigTable, "Le Trésorier");
            document.add(sigTable);

            Paragraph footer = new Paragraph(
                    "Procès-verbal certifié généré le " + LocalDateTime.now().format(DATE_FMT) + " par la Plateforme Njangi.",
                    new Font(Font.HELVETICA, 8, Font.ITALIC, SLATE_MUTED)
            );
            footer.setAlignment(Element.ALIGN_CENTER);
            document.add(footer);

            document.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new BusinessException("Impossible de générer le procès-verbal PDF : " + ex.getMessage());
        }
    }

    private void ajouterTitreSection(Document doc, String titre) throws Exception {
        Paragraph p = new Paragraph(titre, new Font(Font.HELVETICA, 12, Font.BOLD, EMERALD_DARK));
        p.setSpacingBefore(4);
        p.setSpacingAfter(6);
        doc.add(p);
    }

    private void ajouterLigne(PdfPTable table, String label, String valeur) {
        PdfPCell k = new PdfPCell(new Phrase(label, new Font(Font.HELVETICA, 9, Font.BOLD, SLATE_MUTED)));
        k.setBackgroundColor(BG_LIGHT);
        k.setBorderColor(BORDER_LIGHT);
        k.setPadding(7);

        PdfPCell v = new PdfPCell(new Phrase(valeur, new Font(Font.HELVETICA, 10, Font.NORMAL, SLATE_DARK)));
        v.setBorderColor(BORDER_LIGHT);
        v.setPadding(7);

        table.addCell(k);
        table.addCell(v);
    }

    private void ajouterKpi(PdfPTable table, String label, String val) {
        PdfPCell cell = new PdfPCell();
        cell.setBackgroundColor(BG_LIGHT);
        cell.setBorderColor(BORDER_LIGHT);
        cell.setPadding(8);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        Paragraph l = new Paragraph(label, new Font(Font.HELVETICA, 8, Font.BOLD, SLATE_MUTED));
        l.setAlignment(Element.ALIGN_CENTER);
        Paragraph v = new Paragraph(val, new Font(Font.HELVETICA, 11, Font.BOLD, SLATE_DARK));
        v.setAlignment(Element.ALIGN_CENTER);
        v.setSpacingBefore(3);
        cell.addElement(l);
        cell.addElement(v);
        table.addCell(cell);
    }

    private void ajouterEnTeteTableau(PdfPTable table, String... headers) {
        Font hFont = new Font(Font.HELVETICA, 9, Font.BOLD, Color.WHITE);
        for (String h : headers) {
            PdfPCell c = new PdfPCell(new Phrase(h, hFont));
            c.setBackgroundColor(SLATE_DARK);
            c.setBorderColor(BORDER_LIGHT);
            c.setPadding(6);
            table.addCell(c);
        }
    }

    private void ajouterCelluleTableau(PdfPTable table, String text) {
        PdfPCell c = new PdfPCell(new Phrase(text, new Font(Font.HELVETICA, 8, Font.NORMAL, SLATE_DARK)));
        c.setBorderColor(BORDER_LIGHT);
        c.setPadding(6);
        table.addCell(c);
    }

    private void ajouterBlocSignature(PdfPTable table, String titre) {
        PdfPCell c = new PdfPCell();
        c.setBorderColor(BORDER_LIGHT);
        c.setPadding(10);
        c.setMinimumHeight(60);
        Paragraph p = new Paragraph(titre, new Font(Font.HELVETICA, 9, Font.BOLD, SLATE_DARK));
        p.setAlignment(Element.ALIGN_CENTER);
        c.addElement(p);
        table.addCell(c);
    }

    private String safe(Object o) {
        if (o == null) {
            return "—";
        }
        String s = o.toString().trim();
        return s.isEmpty() ? "—" : s;
    }
}
