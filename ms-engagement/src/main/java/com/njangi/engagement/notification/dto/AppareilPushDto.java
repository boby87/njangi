package com.njangi.engagement.notification.dto;

import com.njangi.engagement.notification.entity.AppareilPush;
import com.njangi.engagement.notification.entity.PlateformePush;

import java.time.LocalDateTime;
import java.util.UUID;

public record AppareilPushDto(
        UUID id,
        UUID utilisateurId,
        PlateformePush plateforme,
        String tokenMasque,
        String userAgent,
        boolean actif,
        LocalDateTime creeLe,
        LocalDateTime dernierUsageLe
) {
    public static AppareilPushDto from(AppareilPush a) {
        String raw = a.getTokenFcm();
        String masked = raw != null && raw.length() > 12
                ? raw.substring(0, 6) + "…" + raw.substring(raw.length() - 6)
                : "****";
        return new AppareilPushDto(
                a.getId(),
                a.getUtilisateurId(),
                a.getPlateforme(),
                masked,
                a.getUserAgent(),
                a.isActif(),
                a.getCreeLe(),
                a.getDernierUsageLe()
        );
    }
}
