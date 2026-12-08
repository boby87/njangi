package com.njangi.identite.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Configuration publique SSO exposée aux clients Web et Mobile (sans aucun secret)")
public record SsoPublicConfigDto(
        @Schema(description = "Indique si Google Sign-In OIDC est configuré côté serveur")
        boolean googleEnabled,

        @Schema(description = "Google OAuth2 Client ID public (Web) utilisé par Google Identity Services")
        String googleClientId,

        @Schema(description = "Indique si le mode fallback de développement local est autorisé")
        boolean devFallbackEnabled,

        @Schema(description = "Indique si Sign in with Apple OIDC est configuré côté serveur")
        boolean appleEnabled,

        @Schema(description = "Apple Services ID public utilisé par Sign in with Apple JS")
        String appleClientId,

        @Schema(description = "Indique si Facebook Login Graph API est configuré côté serveur")
        boolean facebookEnabled,

        @Schema(description = "Facebook App ID public utilisé par Facebook SDK")
        String facebookAppId
) {
    public SsoPublicConfigDto(boolean googleEnabled, String googleClientId, boolean devFallbackEnabled) {
        this(googleEnabled, googleClientId, devFallbackEnabled, false, "", false, "");
    }
}
