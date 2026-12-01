package com.njangi.finances.paiement.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Métadonnées d'une preuve de paiement Cash stockée sur le serveur")
public record PreuveUploadResponse(
        @Schema(description = "Nom unique du fichier stocké", example = "preuve-a1b2c3d4.jpg")
        String nomFichier,

        @Schema(description = "Chemin relatif API pour consulter la preuve", example = "/api/v1/paiements/preuves/preuve-a1b2c3d4.jpg")
        String url,

        @Schema(description = "Type MIME validé", example = "image/jpeg")
        String contentType,

        @Schema(description = "Taille du fichier en octets", example = "184220")
        long tailleOctets
) {}
