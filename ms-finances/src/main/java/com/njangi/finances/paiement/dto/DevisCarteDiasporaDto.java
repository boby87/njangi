package com.njangi.finances.paiement.dto;

import java.math.BigDecimal;

public record DevisCarteDiasporaDto(
        BigDecimal montantXaf,
        String deviseOrigine,
        BigDecimal montantDeviseOrigine,
        BigDecimal tauxChange,
        boolean stripeActif
) {
}
