package com.njangi.engagement.notification.dto;

import com.njangi.engagement.notification.entity.PlateformePush;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EnregistrerAppareilPushRequest(
        @NotBlank(message = "Le jeton Push/FCM est obligatoire")
        @Size(max = 512)
        String tokenFcm,

        PlateformePush plateforme,

        @Size(max = 255)
        String userAgent
) {
}
