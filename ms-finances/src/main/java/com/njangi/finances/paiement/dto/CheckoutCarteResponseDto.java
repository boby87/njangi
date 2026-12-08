package com.njangi.finances.paiement.dto;

import java.math.BigDecimal;

public record CheckoutCarteResponseDto(
        PaiementDto paiement,
        String deviseOrigine,
        BigDecimal montantDeviseOrigine,
        BigDecimal tauxChange,
        String stripeSessionId,
        String checkoutUrl,
        boolean modeSimulation
) {
}
