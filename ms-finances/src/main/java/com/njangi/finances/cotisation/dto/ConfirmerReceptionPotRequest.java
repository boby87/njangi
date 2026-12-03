package com.njangi.finances.cotisation.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Confirmation explicite d'accusé de réception d'un pot décaissé par le bénéficiaire (F-10)")
public record ConfirmerReceptionPotRequest(
        @Schema(description = "Commentaire ou référence de confirmation du bénéficiaire", example = "Fonds bien reçus sur mon compte MTN MoMo")
        String commentaire
) {
}
