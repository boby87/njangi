package com.njangi.identite.infrastructure.adapter.out.sso;

import com.njangi.identite.domain.exception.BusinessException;
import com.njangi.identite.domain.model.SocialUserProfile;
import com.njangi.identite.domain.port.out.SocialTokenVerifierPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Adaptateur sortant SSO multi-fournisseurs (F-02b / F-02c) :
 * - GOOGLE : vérification cryptographique OIDC RS256 via JWKS Google
 * - APPLE  : vérification cryptographique OIDC RS256 via JWKS Apple (appleid.apple.com/auth/keys)
 * - FACEBOOK : vérification du jeton d'accès auprès de Facebook Graph API (+ debug_token si appSecret défini)
 */
@Component
@EnableConfigurationProperties(SsoProperties.class)
public class GoogleOidcTokenVerifierAdapter implements SocialTokenVerifierPort {

    private static final Logger log = LoggerFactory.getLogger(GoogleOidcTokenVerifierAdapter.class);

    private final SsoProperties properties;
    private final RestClient restClient;
    private volatile JwtDecoder googleJwtDecoder;
    private volatile JwtDecoder appleJwtDecoder;

    @Autowired
    public GoogleOidcTokenVerifierAdapter(SsoProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.builder().build();
    }

    /**
     * Constructeur dédié aux tests unitaires permettant d'injecter un JwtDecoder RSA Google en mémoire.
     */
    public GoogleOidcTokenVerifierAdapter(SsoProperties properties, JwtDecoder customGoogleDecoder) {
        this.properties = properties;
        this.restClient = RestClient.builder().build();
        this.googleJwtDecoder = customGoogleDecoder;
    }

    /**
     * Constructeur dédié aux tests unitaires permettant d'injecter des JwtDecoder RSA Google et Apple en mémoire.
     */
    public GoogleOidcTokenVerifierAdapter(
            SsoProperties properties,
            JwtDecoder customGoogleDecoder,
            JwtDecoder customAppleDecoder
    ) {
        this.properties = properties;
        this.restClient = RestClient.builder().build();
        this.googleJwtDecoder = customGoogleDecoder;
        this.appleJwtDecoder = customAppleDecoder;
    }

    @Override
    public SocialUserProfile verifierEtExtraire(
            String provider,
            String token,
            String fallbackProviderId,
            String fallbackEmail,
            String fallbackNom,
            String fallbackPrenom,
            String fallbackPhotoUrl
    ) {
        String normalizedProvider = provider == null ? "" : provider.trim().toUpperCase(Locale.ROOT);
        return switch (normalizedProvider) {
            case "GOOGLE" -> verifyGoogle(token, fallbackProviderId, fallbackEmail, fallbackNom, fallbackPrenom, fallbackPhotoUrl);
            case "APPLE" -> verifyApple(token, fallbackProviderId, fallbackEmail, fallbackNom, fallbackPrenom, fallbackPhotoUrl);
            case "FACEBOOK" -> verifyFacebook(token, fallbackProviderId, fallbackEmail, fallbackNom, fallbackPrenom, fallbackPhotoUrl);
            default -> throw new BusinessException(
                    "Fournisseur SSO non supporté : " + provider + ". Utilisez 'GOOGLE', 'APPLE' ou 'FACEBOOK'."
            );
        };
    }

    @Override
    public boolean isGoogleConfigured() {
        return !properties.getGoogle().resolveAllClientIds().isEmpty();
    }

    @Override
    public String getPrimaryGoogleClientId() {
        return properties.getGoogle().resolvePrimaryWebClientId();
    }

    @Override
    public boolean isAppleConfigured() {
        return !properties.getApple().resolveAllClientIds().isEmpty();
    }

    @Override
    public String getPrimaryAppleClientId() {
        return properties.getApple().resolvePrimaryClientId();
    }

    @Override
    public boolean isFacebookConfigured() {
        return properties.getFacebook().isConfigured();
    }

    @Override
    public String getFacebookAppId() {
        return properties.getFacebook().getAppId() != null ? properties.getFacebook().getAppId().trim() : "";
    }

    @Override
    public boolean isDevFallbackEnabled() {
        return properties.isAllowDevFallback();
    }

    private SocialUserProfile verifyGoogle(
            String idToken,
            String fallbackProviderId,
            String fallbackEmail,
            String fallbackNom,
            String fallbackPrenom,
            String fallbackPhotoUrl
    ) {
        List<String> allowedClientIds = properties.getGoogle().resolveAllClientIds();
        boolean hasToken = idToken != null && !idToken.isBlank();

        if (hasToken && (!allowedClientIds.isEmpty() || !properties.isAllowDevFallback())) {
            if (allowedClientIds.isEmpty()) {
                throw new BusinessException(
                        "Google Sign-In n'est pas encore configuré sur le serveur (variable GOOGLE_CLIENT_ID manquante)."
                );
            }
            return decodeAndValidateGoogleIdToken(idToken.trim(), allowedClientIds);
        }

        if (!allowedClientIds.isEmpty()) {
            throw new BusinessException("Le jeton Google ID Token (credential) est obligatoire.");
        }

        return handleDevFallbackOnly(
                "GOOGLE",
                fallbackProviderId,
                fallbackEmail,
                fallbackNom,
                fallbackPrenom,
                fallbackPhotoUrl
        );
    }

    private SocialUserProfile verifyApple(
            String idToken,
            String fallbackProviderId,
            String fallbackEmail,
            String fallbackNom,
            String fallbackPrenom,
            String fallbackPhotoUrl
    ) {
        List<String> allowedClientIds = properties.getApple().resolveAllClientIds();
        boolean hasToken = idToken != null && !idToken.isBlank();

        if (hasToken && (!allowedClientIds.isEmpty() || !properties.isAllowDevFallback())) {
            if (allowedClientIds.isEmpty()) {
                throw new BusinessException(
                        "Sign in with Apple n'est pas encore configuré sur le serveur (variable APPLE_SERVICE_ID manquante)."
                );
            }
            return decodeAndValidateAppleIdToken(idToken.trim(), allowedClientIds, fallbackNom, fallbackPrenom);
        }

        if (!allowedClientIds.isEmpty()) {
            throw new BusinessException("Le jeton Apple ID Token (identityToken) est obligatoire.");
        }

        return handleDevFallbackOnly(
                "APPLE",
                fallbackProviderId,
                fallbackEmail,
                fallbackNom,
                fallbackPrenom,
                fallbackPhotoUrl
        );
    }

    @SuppressWarnings("unchecked")
    private SocialUserProfile verifyFacebook(
            String accessToken,
            String fallbackProviderId,
            String fallbackEmail,
            String fallbackNom,
            String fallbackPrenom,
            String fallbackPhotoUrl
    ) {
        SsoProperties.FacebookProperties fb = properties.getFacebook();
        boolean hasToken = accessToken != null && !accessToken.isBlank();

        if (hasToken && (fb.isConfigured() || !properties.isAllowDevFallback())) {
            if (!fb.isConfigured()) {
                throw new BusinessException(
                        "Facebook Login n'est pas encore configuré sur le serveur (variable FACEBOOK_APP_ID manquante)."
                );
            }
            String token = accessToken.trim();
            if (fb.getAppSecret() != null && !fb.getAppSecret().isBlank()) {
                verifierFacebookAppToken(fb, token);
            }

            try {
                Map<String, Object> profile = restClient.get()
                        .uri(fb.getGraphBaseUrl() + "/me?fields=id,email,first_name,last_name,name,picture.type(large)&access_token={token}", token)
                        .retrieve()
                        .body(Map.class);
                if (profile == null || profile.get("id") == null) {
                    throw new BusinessException("Impossible de récupérer votre profil Facebook.");
                }
                String sub = profile.get("id").toString();
                String email = profile.get("email") != null ? profile.get("email").toString() : null;
                String firstName = profile.get("first_name") != null ? profile.get("first_name").toString() : fallbackPrenom;
                String lastName = profile.get("last_name") != null ? profile.get("last_name").toString() : fallbackNom;
                String photoUrl = extractFacebookPictureUrl(profile.get("picture"));

                return new SocialUserProfile(
                        "FACEBOOK",
                        sub,
                        email,
                        email != null && !email.isBlank(),
                        lastName != null && !lastName.isBlank() ? lastName : "Njangi",
                        firstName != null && !firstName.isBlank() ? firstName : "Membre",
                        photoUrl
                );
            } catch (BusinessException ex) {
                throw ex;
            } catch (Exception ex) {
                log.warn("Échec vérification Facebook Graph API : {}", ex.getMessage());
                throw new BusinessException("Jeton Facebook invalide ou expiré. Veuillez vous reconnecter via Facebook.");
            }
        }

        if (fb.isConfigured()) {
            throw new BusinessException("Le jeton Facebook Access Token est obligatoire.");
        }

        return handleDevFallbackOnly(
                "FACEBOOK",
                fallbackProviderId,
                fallbackEmail,
                fallbackNom,
                fallbackPrenom,
                fallbackPhotoUrl
        );
    }

    @SuppressWarnings("unchecked")
    private void verifierFacebookAppToken(SsoProperties.FacebookProperties fb, String userAccessToken) {
        try {
            String appToken = fb.getAppId().trim() + "|" + fb.getAppSecret().trim();
            Map<String, Object> resp = restClient.get()
                    .uri(fb.getGraphBaseUrl() + "/debug_token?input_token={input}&access_token={app}", userAccessToken, appToken)
                    .retrieve()
                    .body(Map.class);
            Object dataObj = resp != null ? resp.get("data") : null;
            if (!(dataObj instanceof Map<?, ?> data)
                    || !Boolean.TRUE.equals(data.get("is_valid"))
                    || !fb.getAppId().trim().equals(String.valueOf(data.get("app_id")))) {
                throw new BusinessException("Ce jeton Facebook n'est pas valide pour l'application Njangi.");
            }
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Échec debug_token Facebook : {}", ex.getMessage());
            throw new BusinessException("Impossible de vérifier l'authenticité du jeton Facebook.");
        }
    }

    private String extractFacebookPictureUrl(Object pictureObj) {
        if (pictureObj instanceof Map<?, ?> pic && pic.get("data") instanceof Map<?, ?> data && data.get("url") != null) {
            return data.get("url").toString();
        }
        return null;
    }

    private SocialUserProfile decodeAndValidateGoogleIdToken(String idToken, List<String> allowedClientIds) {
        Jwt jwt;
        try {
            jwt = getOrCreateGoogleDecoder().decode(idToken);
        } catch (JwtException ex) {
            log.warn("Échec de validation cryptographique du Google ID Token : {}", ex.getMessage());
            throw new BusinessException("Jeton Google invalide ou expiré. Veuillez vous reconnecter via Google.");
        }

        String issuer = jwt.getIssuer() != null ? jwt.getIssuer().toString() : jwt.getClaimAsString("iss");
        List<String> allowedIssuers = properties.getGoogle().getIssuers();
        if (issuer == null || !allowedIssuers.contains(issuer)) {
            log.warn("Issuer Google non autorisé : {}", issuer);
            throw new BusinessException("Émetteur du jeton Google non autorisé.");
        }

        List<String> audiences = jwt.getAudience();
        boolean audienceValide = audiences != null && audiences.stream().anyMatch(allowedClientIds::contains);
        if (!audienceValide) {
            log.warn("Audience Google invalide : aud={}, attendus={}", audiences, allowedClientIds);
            throw new BusinessException("Ce jeton Google n'a pas été émis pour l'application Njangi.");
        }

        String sub = jwt.getSubject();
        if (sub == null || sub.isBlank()) {
            throw new BusinessException("Identifiant utilisateur (sub) absent du jeton Google.");
        }

        String email = jwt.getClaimAsString("email");
        Boolean emailVerifiedClaim = jwt.getClaim("email_verified");
        boolean emailVerified = Boolean.TRUE.equals(emailVerifiedClaim);

        String givenName = jwt.getClaimAsString("given_name");
        String familyName = jwt.getClaimAsString("family_name");
        String fullName = jwt.getClaimAsString("name");

        if ((givenName == null || givenName.isBlank()) && fullName != null && !fullName.isBlank()) {
            String[] parts = fullName.trim().split("\\s+", 2);
            givenName = parts[0];
            if ((familyName == null || familyName.isBlank()) && parts.length > 1) {
                familyName = parts[1];
            }
        }

        String picture = jwt.getClaimAsString("picture");

        return new SocialUserProfile(
                "GOOGLE",
                sub,
                email,
                emailVerified,
                familyName != null ? familyName : "Njangi",
                givenName != null ? givenName : "Membre",
                picture
        );
    }

    private SocialUserProfile decodeAndValidateAppleIdToken(
            String idToken,
            List<String> allowedClientIds,
            String fallbackNom,
            String fallbackPrenom
    ) {
        Jwt jwt;
        try {
            jwt = getOrCreateAppleDecoder().decode(idToken);
        } catch (JwtException ex) {
            log.warn("Échec de validation cryptographique du Apple ID Token : {}", ex.getMessage());
            throw new BusinessException("Jeton Apple invalide ou expiré. Veuillez vous reconnecter via Apple.");
        }

        String issuer = jwt.getIssuer() != null ? jwt.getIssuer().toString() : jwt.getClaimAsString("iss");
        String expectedIssuer = properties.getApple().getIssuer();
        if (issuer == null || !expectedIssuer.equals(issuer)) {
            log.warn("Issuer Apple non autorisé : {}", issuer);
            throw new BusinessException("Émetteur du jeton Apple non autorisé.");
        }

        List<String> audiences = jwt.getAudience();
        boolean audienceValide = audiences != null && audiences.stream().anyMatch(allowedClientIds::contains);
        if (!audienceValide) {
            log.warn("Audience Apple invalide : aud={}, attendus={}", audiences, allowedClientIds);
            throw new BusinessException("Ce jeton Apple n'a pas été émis pour l'application Njangi.");
        }

        String sub = jwt.getSubject();
        if (sub == null || sub.isBlank()) {
            throw new BusinessException("Identifiant utilisateur (sub) absent du jeton Apple.");
        }

        String email = jwt.getClaimAsString("email");
        Object emailVerifiedRaw = jwt.getClaim("email_verified");
        boolean emailVerified = Boolean.TRUE.equals(emailVerifiedRaw)
                || "true".equalsIgnoreCase(String.valueOf(emailVerifiedRaw));

        String nom = fallbackNom != null && !fallbackNom.isBlank() ? fallbackNom.trim() : "Njangi";
        String prenom = fallbackPrenom != null && !fallbackPrenom.isBlank() ? fallbackPrenom.trim() : "Membre";

        return new SocialUserProfile(
                "APPLE",
                sub,
                email,
                emailVerified,
                nom,
                prenom,
                null
        );
    }

    private SocialUserProfile handleDevFallbackOnly(
            String provider,
            String fallbackProviderId,
            String fallbackEmail,
            String fallbackNom,
            String fallbackPrenom,
            String fallbackPhotoUrl
    ) {
        if (!properties.isAllowDevFallback()) {
            throw new BusinessException(
                    "Authentification SSO " + provider + " non configurée sur le serveur."
            );
        }
        if (fallbackProviderId == null || fallbackProviderId.isBlank()) {
            throw new BusinessException("Identifiant fournisseur (providerId) ou jeton SSO obligatoire.");
        }

        log.warn("Mode DEV SSO actif (njangi.sso.allow-dev-fallback=true) : authentification {} simulée pour {}",
                provider, fallbackProviderId);

        return new SocialUserProfile(
                provider,
                fallbackProviderId,
                fallbackEmail,
                fallbackEmail != null && !fallbackEmail.isBlank(),
                fallbackNom,
                fallbackPrenom,
                fallbackPhotoUrl
        );
    }

    private JwtDecoder getOrCreateGoogleDecoder() {
        JwtDecoder decoder = this.googleJwtDecoder;
        if (decoder == null) {
            synchronized (this) {
                decoder = this.googleJwtDecoder;
                if (decoder == null) {
                    decoder = NimbusJwtDecoder.withJwkSetUri(properties.getGoogle().getJwkSetUri()).build();
                    this.googleJwtDecoder = decoder;
                }
            }
        }
        return decoder;
    }

    private JwtDecoder getOrCreateAppleDecoder() {
        JwtDecoder decoder = this.appleJwtDecoder;
        if (decoder == null) {
            synchronized (this) {
                decoder = this.appleJwtDecoder;
                if (decoder == null) {
                    decoder = NimbusJwtDecoder.withJwkSetUri(properties.getApple().getJwkSetUri()).build();
                    this.appleJwtDecoder = decoder;
                }
            }
        }
        return decoder;
    }
}
