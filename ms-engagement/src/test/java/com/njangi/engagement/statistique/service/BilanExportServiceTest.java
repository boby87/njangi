package com.njangi.engagement.statistique.service;

import com.njangi.engagement.statistique.dto.BilanFinancierDto;
import com.njangi.engagement.statistique.dto.StatistiqueGroupeDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BilanExportServiceTest {

    @Mock
    private StatistiqueService statistiqueService;

    private BilanExportService exportService;

    @BeforeEach
    void setUp() {
        exportService = new BilanExportService(statistiqueService);
    }

    @Test
    @DisplayName("Exporte un fichier CSV UTF-8 BOM compatible Excel et un PDF valide (%PDF-)")
    void testExportCsvEtPdf() {
        UUID groupeId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        StatistiqueGroupeDto stat = new StatistiqueGroupeDto(
                UUID.randomUUID(), groupeId, sessionId,
                new BigDecimal("500000"), new BigDecimal("250000"), new BigDecimal("265000"),
                new BigDecimal("15000"), new BigDecimal("200000"), new BigDecimal("300000"),
                12, 4, new BigDecimal("92.5"), new BigDecimal("88.0"), LocalDateTime.now()
        );
        BilanFinancierDto bilan = new BilanFinancierDto(
                groupeId, sessionId,
                new BigDecimal("265000"), new BigDecimal("500000"), new BigDecimal("250000"),
                new BigDecimal("15000"),
                Map.of("CASH", new BigDecimal("200000"), "MOBILE_MONEY", new BigDecimal("300000")),
                new BigDecimal("92.5"), new BigDecimal("88.0"),
                "EXCELLENTE", 12, 4, LocalDateTime.now()
        );

        when(statistiqueService.findByGroupe(groupeId)).thenReturn(List.of(stat));
        when(statistiqueService.genererBilanFinancier(groupeId, sessionId)).thenReturn(bilan);

        byte[] csvBytes = exportService.exporterCsv(groupeId, sessionId);
        String csv = new String(csvBytes, StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFFNJANGI - BILAN FINANCIER");
        assertThat(csv).contains("Total Cotisations Collectees;500000;XAF");
        assertThat(csv).contains("Solde Net en Caisse;265000;XAF");
        assertThat(csv).contains("HISTORIQUE DES SESSIONS");

        byte[] pdfBytes = exportService.exporterPdf(groupeId, sessionId);
        assertThat(pdfBytes.length).isGreaterThan(500);
        assertThat(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }
}
