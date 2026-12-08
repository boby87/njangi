package com.njangi.identite.infrastructure.adapter.out.sso;

import com.njangi.identite.domain.exception.BusinessException;
import com.njangi.identite.domain.model.SocialUserProfile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AppleFacebookSsoAdapterTest {

    @Test
    @DisplayName("Valide un Apple ID Token OIDC (iss + aud + email_verified string 'true')")
    void testAppleOidcValidationOk() {
        SsoProperties props = new SsoProperties();
        props.getApple().setServiceId("com.njangi.web");

        Jwt appleJwt = new Jwt(
                "apple-token-value",
                Instant.now().minusSeconds(10),
                Instant.now().plusSeconds(300),
                Map.of("alg", "RS256"),
                Map.of(
                        "iss", "https://appleid.apple.com",
                        "aud", List.of("com.njangi.web"),
                        "sub", "001234.apple-sub.9999",
                        "email", "diaspora@icloud.com",
                        "email_verified", "true"
                )
        );
        JwtDecoder appleDecoder = token -> appleJwt;

        GoogleOidcTokenVerifierAdapter adapter = new GoogleOidcTokenVerifierAdapter(props, null, appleDecoder);
        assertTrue(adapter.isAppleConfigured());
        assertEquals("com.njangi.web", adapter.getPrimaryAppleClientId());

        SocialUserProfile profile = adapter.verifierEtExtraire(
                "APPLE", "apple-token-value", null, null, "Mbarga", "Diane", null
        );

        assertEquals("APPLE", profile.provider());
        assertEquals("001234.apple-sub.9999", profile.providerId());
        assertEquals("diaspora@icloud.com", profile.email());
        assertTrue(profile.emailVerified());
        assertEquals("Mbarga", profile.nom());
        assertEquals("Diane", profile.prenom());
    }

    @Test
    @DisplayName("Rejette un Apple ID Token avec mauvaise audience ou mauvais issuer")
    void testAppleOidcRejetMauvaiseAudience() {
        SsoProperties props = new SsoProperties();
        props.getApple().setServiceId("com.njangi.web");

        Jwt wrongAudJwt = new Jwt(
                "apple-token-value",
                Instant.now().minusSeconds(10),
                Instant.now().plusSeconds(300),
                Map.of("alg", "RS256"),
                Map.of(
                        "iss", "https://appleid.apple.com",
                        "aud", List.of("com.other.app"),
                        "sub", "001234.apple-sub.9999"
                )
        );
        GoogleOidcTokenVerifierAdapter adapter = new GoogleOidcTokenVerifierAdapter(props, null, t -> wrongAudJwt);

        assertThrows(BusinessException.class, () ->
                adapter.verifierEtExtraire("APPLE", "apple-token-value", null, null, null, null, null));
    }

    @Test
    @DisplayName("Rejette tout fournisseur SSO non supporté")
    void testFournisseurNonSupporte() {
        SsoProperties props = new SsoProperties();
        GoogleOidcTokenVerifierAdapter adapter = new GoogleOidcTokenVerifierAdapter(props);

        assertThrows(BusinessException.class, () ->
                adapter.verifierEtExtraire("TWITTER", "tok", null, null, null, null, null));
    }
}
