package com.njangi.finances.cotisation.dto;

import com.njangi.finances.cotisation.entity.ModeVersement;
import com.njangi.finances.cotisation.entity.StatutPot;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record PotSessionDto(
        UUID id,
        UUID groupeId,
        UUID sessionTontineId,
        UUID reunionId,
        UUID membreBeneficiaireId,
        int ordrePassage,
        BigDecimal montantTotal,
        BigDecimal montantNet,
        BigDecimal fraisGestion,
        StatutPot statut,
        ModeVersement modeVersement,
        String referencePaiement,
        boolean accuseReceptionConfirme,
        LocalDateTime dateAccuseReception,
        String commentaireReception,
        String modeOrdre,
        LocalDateTime dateAttribution,
        LocalDateTime dateVersement,
        LocalDateTime createdAt
) {
}
