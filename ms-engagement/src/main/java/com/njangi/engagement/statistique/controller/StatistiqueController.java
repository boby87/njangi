package com.njangi.engagement.statistique.controller;

import com.njangi.engagement.common.ApiResponse;
import com.njangi.engagement.statistique.dto.BilanFinancierDto;
import com.njangi.engagement.statistique.dto.StatistiqueGroupeDto;
import com.njangi.engagement.statistique.service.BilanExportService;
import com.njangi.engagement.statistique.service.StatistiqueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/statistiques")
@Tag(name = "Statistiques & Reporting", description = "API de reporting, bilans de trésorerie, exports CSV/PDF et indicateurs de performance Njangi")
public class StatistiqueController {

    private final StatistiqueService statistiqueService;
    private final BilanExportService bilanExportService;

    @Autowired
    public StatistiqueController(StatistiqueService statistiqueService, BilanExportService bilanExportService) {
        this.statistiqueService = statistiqueService;
        this.bilanExportService = bilanExportService;
    }

    public StatistiqueController(StatistiqueService statistiqueService) {
        this(statistiqueService, null);
    }

    @GetMapping("/groupe/{groupeId}")
    @Operation(summary = "Historique des statistiques d'un groupe", description = "Retourne la liste des agrégats pour l'ensemble des sessions d'un groupe")
    public ResponseEntity<ApiResponse<List<StatistiqueGroupeDto>>> findByGroupe(@PathVariable UUID groupeId) {
        List<StatistiqueGroupeDto> stats = statistiqueService.findByGroupe(groupeId);
        return ResponseEntity.ok(ApiResponse.success(stats));
    }

    @GetMapping("/groupe/{groupeId}/session/{sessionId}")
    @Operation(summary = "Statistiques d'une session", description = "Retourne les agrégats financiers et de présence pour une session précise")
    public ResponseEntity<ApiResponse<StatistiqueGroupeDto>> findByGroupeAndSession(
            @PathVariable UUID groupeId,
            @PathVariable UUID sessionId) {
        StatistiqueGroupeDto stat = statistiqueService.findByGroupeAndSession(groupeId, sessionId);
        return ResponseEntity.ok(ApiResponse.success(stat));
    }

    @PostMapping("/groupe/{groupeId}/session/{sessionId}/calculer")
    @Operation(summary = "Recalculer les statistiques d'une session", description = "Force le recalcul et la synchronisation des agrégats pour une session")
    public ResponseEntity<ApiResponse<StatistiqueGroupeDto>> calculer(
            @PathVariable UUID groupeId,
            @PathVariable UUID sessionId) {
        StatistiqueGroupeDto stat = statistiqueService.calculer(groupeId, sessionId);
        return ResponseEntity.ok(ApiResponse.success(stat, "Statistiques recalculées avec succès"));
    }

    @GetMapping("/groupe/{groupeId}/session/{sessionId}/bilan")
    @Operation(summary = "Bilan financier consolidé", description = "Génère un bilan complet de trésorerie : caisse cash vs mobile money, décaissements, pénalités et ratio de recouvrement")
    public ResponseEntity<ApiResponse<BilanFinancierDto>> genererBilan(
            @PathVariable UUID groupeId,
            @PathVariable UUID sessionId) {
        BilanFinancierDto bilan = statistiqueService.genererBilanFinancier(groupeId, sessionId);
        return ResponseEntity.ok(ApiResponse.success(bilan, "Bilan financier généré avec succès"));
    }

    @GetMapping("/groupe/{groupeId}/export/csv")
    @Operation(summary = "Exporter le bilan financier en CSV compatible Excel (F-22)")
    public ResponseEntity<byte[]> exporterBilanCsv(
            @PathVariable UUID groupeId,
            @RequestParam(required = false) UUID sessionId) {
        byte[] csv = bilanExportService.exporterCsv(groupeId, sessionId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("bilan-njangi-" + groupeId.toString().substring(0, 8) + ".csv")
                .build());
        return ResponseEntity.ok().headers(headers).body(csv);
    }

    @GetMapping("/groupe/{groupeId}/export/pdf")
    @Operation(summary = "Exporter le bilan financier officiel en PDF certifié SHA-256 (F-22)")
    public ResponseEntity<byte[]> exporterBilanPdf(
            @PathVariable UUID groupeId,
            @RequestParam(required = false) UUID sessionId) {
        byte[] pdf = bilanExportService.exporterPdf(groupeId, sessionId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("bilan-njangi-" + groupeId.toString().substring(0, 8) + ".pdf")
                .build());
        return ResponseEntity.ok().headers(headers).body(pdf);
    }
}
