package com.njangi.gouvernance.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record DeclarerProcurationRequest(
        UUID membreId,
        @NotNull(message = "Le mandataire (représentant) est obligatoire")
        UUID mandataireId,
        @Size(max = 300)
        String justification
) {}
