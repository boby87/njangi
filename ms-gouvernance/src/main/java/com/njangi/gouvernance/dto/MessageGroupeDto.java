package com.njangi.gouvernance.dto;

import com.njangi.gouvernance.entity.RoleMembre;
import com.njangi.gouvernance.entity.TypeMessageGroupe;

import java.time.LocalDateTime;
import java.util.UUID;

public record MessageGroupeDto(
        UUID id,
        UUID groupeId,
        UUID auteurId,
        String auteurNom,
        RoleMembre auteurRole,
        TypeMessageGroupe typeMessage,
        String contenu,
        String pieceJointeUrl,
        String pieceJointeNom,
        boolean estEpingle,
        LocalDateTime createdAt
) {
}
