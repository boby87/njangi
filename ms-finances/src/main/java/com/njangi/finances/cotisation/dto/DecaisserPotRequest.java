package com.njangi.finances.cotisation.dto;

import com.njangi.finances.cotisation.entity.ModeVersement;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public record DecaisserPotRequest(
        @NotNull(message = "Le mode de versement est obligatoire")
        ModeVersement modeVersement,

        String referencePaiement,

        BigDecimal montantNet,

        @PositiveOrZero(message = "Les frais de gestion ne peuvent pas être négatifs")
        BigDecimal fraisGestion,

        String codeOtp2fa
) {
    public DecaisserPotRequest(ModeVersement modeVersement, String referencePaiement, BigDecimal montantNet) {
        this(modeVersement, referencePaiement, montantNet, null, null);
    }
}
