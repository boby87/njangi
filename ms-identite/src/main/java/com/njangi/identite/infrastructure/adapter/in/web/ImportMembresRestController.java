package com.njangi.identite.infrastructure.adapter.in.web;

import com.njangi.identite.application.dto.ApiResponse;
import com.njangi.identite.domain.port.in.ImporterMembresBatchUseCase;
import com.njangi.identite.domain.port.in.ImporterMembresBatchUseCase.BilanImportMembres;
import com.njangi.identite.domain.port.in.ImporterMembresBatchUseCase.LigneImportMembre;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/membres")
@Tag(name = "Import Excel / CSV (Membres)", description = "Création ou rattachement idempotent en lot de membres issus d'un fichier Excel/CSV (F-31)")
public class ImportMembresRestController {

    private final ImporterMembresBatchUseCase importerMembresBatchUseCase;

    public ImportMembresRestController(ImporterMembresBatchUseCase importerMembresBatchUseCase) {
        this.importerMembresBatchUseCase = importerMembresBatchUseCase;
    }

    public record ImportMembreHttpLigne(
            int ligneIndex,
            String nom,
            String prenom,
            String telephone,
            String email,
            String ville
    ) {}

    public record ImportMembresBatchHttpRequest(
            @NotEmpty(message = "La liste des membres à importer ne peut pas être vide")
            List<@Valid ImportMembreHttpLigne> membres
    ) {
        public ImportMembresBatchHttpRequest {
            membres = membres == null ? List.of() : List.copyOf(membres);
        }
    }

    @PostMapping("/import-batch")
    @Operation(summary = "Importer en lot les membres d'une association existante (idempotent par téléphone/email)")
    public ResponseEntity<ApiResponse<BilanImportMembres>> importerLot(
            @Valid @RequestBody ImportMembresBatchHttpRequest request
    ) {
        List<LigneImportMembre> lignes = new ArrayList<>(request.membres().size());
        for (ImportMembreHttpLigne m : request.membres()) {
            lignes.add(new LigneImportMembre(
                    m.ligneIndex(),
                    m.nom(),
                    m.prenom(),
                    m.telephone(),
                    m.email(),
                    m.ville()
            ));
        }
        BilanImportMembres bilan = importerMembresBatchUseCase.importerLot(lignes);
        String msg = String.format(
                "Import identité terminé : %d créé(s), %d existant(s) rattaché(s), %d erreur(s).",
                bilan.crees(), bilan.existantsRattaches(), bilan.erreurs()
        );
        return ResponseEntity.ok(ApiResponse.success(msg, bilan));
    }
}
