package com.njangi.gouvernance.dto;

import com.njangi.gouvernance.entity.RoleMembre;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record ImportMembresGroupeRequest(
        @NotEmpty(message = "La liste des membres à rattacher ne peut pas être vide")
        List<@Valid LigneMembreGroupe> membres
) {
    public ImportMembresGroupeRequest {
        membres = membres == null ? List.of() : List.copyOf(membres);
    }

    public record LigneMembreGroupe(
            @NotNull(message = "L'identifiant du membre est obligatoire")
            UUID membreId,
            RoleMembre role
    ) {}
}
