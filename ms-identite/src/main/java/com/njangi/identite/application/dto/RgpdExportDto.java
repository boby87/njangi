package com.njangi.identite.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Export portable JSON des données personnelles de l'utilisateur — RGPD Art. 15 & 20 (F-24)")
public record RgpdExportDto(
        String format,
        LocalDateTime exporteLe,
        UtilisateurDto profil,
        String fournisseurAuth,
        LocalDateTime cguAccepteesLe,
        String versionCgu,
        List<AdhesionGroupeDto> adhesionsGroupes,
        String baseLegale,
        String contactDpo
) {
    public RgpdExportDto {
        adhesionsGroupes = adhesionsGroupes == null ? List.of() : List.copyOf(adhesionsGroupes);
    }
}
