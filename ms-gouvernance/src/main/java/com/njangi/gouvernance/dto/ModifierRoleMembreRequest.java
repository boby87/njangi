package com.njangi.gouvernance.dto;

import com.njangi.gouvernance.entity.RoleMembre;
import jakarta.validation.constraints.NotNull;

public record ModifierRoleMembreRequest(
        @NotNull(message = "Le nouveau rôle est obligatoire")
        RoleMembre role
) {}
