package com.njangi.identite.application.dto;

import jakarta.validation.constraints.Size;

public record DecisionKycRequest(
        boolean approuve,
        @Size(max = 500, message = "Le motif ne peut pas dépasser 500 caractères")
        String motifRejet
) {
}
