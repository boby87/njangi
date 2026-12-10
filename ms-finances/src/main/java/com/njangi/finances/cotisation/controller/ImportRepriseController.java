package com.njangi.finances.cotisation.controller;

import com.njangi.finances.common.ApiResponse;
import com.njangi.finances.cotisation.dto.ImportRepriseDtos.ImportRepriseRequest;
import com.njangi.finances.cotisation.dto.ImportRepriseDtos.ImportRepriseResponse;
import com.njangi.finances.cotisation.service.ImportRepriseExcelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cotisations")
@Tag(name = "Import Excel / CSV (Finances)", description = "Reprise historique ACID et idempotente des parts, cotisations/paiements et prêts depuis Excel/CSV (F-31)")
public class ImportRepriseController {

    private final ImportRepriseExcelService importService;

    public ImportRepriseController(ImportRepriseExcelService importService) {
        this.importService = importService;
    }

    @PostMapping("/import-reprise/{groupeId}")
    @Operation(summary = "Importer en lot les parts, l'historique de cotisations/paiements et les prêts en cours d'une association existante")
    public ResponseEntity<ApiResponse<ImportRepriseResponse>> importerReprise(
            @PathVariable UUID groupeId,
            @Valid @RequestBody ImportRepriseRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId
    ) {
        ImportRepriseResponse bilan = importService.importerReprise(groupeId, request, acteurId);
        String msg = String.format(
                "Reprise financière réussie : %d part(s), %d cotisation(s)/paiement(s), %d prêt(s) importé(s).",
                bilan.partsImportees(), bilan.paiementsImportes(), bilan.pretsImportes()
        );
        return ResponseEntity.ok(ApiResponse.success(bilan, msg));
    }
}
