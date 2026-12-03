package com.njangi.engagement.audit.controller;

import com.njangi.engagement.audit.dto.AuditIntegriteDto;
import com.njangi.engagement.audit.dto.AuditLogDto;
import com.njangi.engagement.audit.service.AuditLogService;
import com.njangi.engagement.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/api/v1/statistiques/audit", "/api/v1/audit"})
@Tag(name = "Journal d'Audit Immuable", description = "Traçabilité cryptographique SHA-256 des actions sensibles (F-23c)")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @GetMapping("/groupe/{groupeId}")
    @Operation(summary = "Consulter le journal d'audit immuable d'un groupe")
    public ResponseEntity<ApiResponse<List<AuditLogDto>>> listerParGroupe(
            @PathVariable UUID groupeId,
            @RequestParam(required = false) String eventType,
            @RequestParam(defaultValue = "100") int limit
    ) {
        List<AuditLogDto> logs = auditLogService.listerParGroupe(groupeId, eventType, limit);
        return ResponseEntity.ok(ApiResponse.success(logs));
    }

    @GetMapping("/recents")
    @Operation(summary = "Consulter les dernières entrées du journal d'audit")
    public ResponseEntity<ApiResponse<List<AuditLogDto>>> listerRecents(
            @RequestParam(defaultValue = "50") int limit
    ) {
        return ResponseEntity.ok(ApiResponse.success(auditLogService.listerRecents(limit)));
    }

    @GetMapping("/integrite")
    @Operation(summary = "Vérifier l'intégrité cryptographique de la chaîne SHA-256 d'audit")
    public ResponseEntity<ApiResponse<AuditIntegriteDto>> verifierIntegrite() {
        AuditIntegriteDto result = auditLogService.verifierIntegriteChaine();
        String message = result.integre()
                ? "Chaîne d'audit intègre (" + result.totalEntrees() + " entrées vérifiées)"
                : "Alerte d'intégrité détectée : " + result.anomalie();
        return ResponseEntity.ok(ApiResponse.success(result, message));
    }
}
