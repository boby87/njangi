package com.njangi.identite.infrastructure.adapter.in.web;

import com.njangi.identite.application.dto.*;
import com.njangi.identite.application.service.AuthService;
import com.njangi.identite.application.service.JwtService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentification", description = "Endpoints d'inscription, connexion, OTP, authentification sociale et gestion des sessions Njangi")
public class AuthController {

    private final AuthService authService;
    private final JwtService jwtService;

    public AuthController(AuthService authService, JwtService jwtService) {
        this.authService = authService;
        this.jwtService = jwtService;
    }

    @PostMapping("/inscrire")
    @Operation(summary = "Inscrire un nouvel utilisateur", description = "Création de compte avec numéro de téléphone (international E.164 ou Cameroun) et mot de passe chiffré")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Compte créé avec succès et jeton JWT émis"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Données invalides ou téléphone/email déjà utilisé")
    })
    public ResponseEntity<ApiResponse<LoginResponse>> inscrire(@Valid @RequestBody InscriptionRequest request) {
        LoginResponse response = authService.inscrire(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Compte Njangi créé avec succès", response));
    }

    @PostMapping({"/connexion", "/login"})
    @Operation(summary = "Connexion par mot de passe", description = "Authentification classique par identifiant (téléphone ou email) et mot de passe")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Authentification réussie"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Identifiant ou mot de passe incorrect")
    })
    public ResponseEntity<ApiResponse<LoginResponse>> connexion(@Valid @RequestBody LoginRequest request) {
        LoginResponse response = authService.connexion(request);
        return ResponseEntity.ok(ApiResponse.success("Connexion réussie", response));
    }

    @PostMapping("/otp/demander")
    @Operation(summary = "Demander un code OTP", description = "Génère un code OTP à 6 chiffres valide 5 minutes et le diffuse via Kafka sur identite.events")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Code OTP généré et transmis"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Identifiant invalide")
    })
    public ResponseEntity<ApiResponse<Void>> demanderOtp(
            @Valid @RequestBody(required = false) DemandeOtpRequest bodyRequest,
            @RequestParam(required = false) String identifiant
    ) {
        String targetIdentifiant = (bodyRequest != null && bodyRequest.identifiant() != null)
                ? bodyRequest.identifiant()
                : identifiant;

        if (targetIdentifiant == null || targetIdentifiant.isBlank()) {
            throw new IllegalArgumentException("Le paramètre 'identifiant' (téléphone ou email) est obligatoire");
        }

        authService.demanderOtp(new DemandeOtpRequest(targetIdentifiant));
        return ResponseEntity.ok(ApiResponse.success("Code OTP généré avec succès", null));
    }

    @PostMapping("/otp/verifier")
    @Operation(summary = "Valider un code OTP", description = "Vérifie le code OTP à 6 chiffres et authentifie l'utilisateur avec un jeton JWT")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "OTP validé avec succès, jeton JWT délivré"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Code OTP incorrect ou expiré")
    })
    public ResponseEntity<ApiResponse<LoginResponse>> verifierOtp(@Valid @RequestBody OtpVerifyRequest request) {
        LoginResponse response = authService.verifierOtp(request);
        return ResponseEntity.ok(ApiResponse.success("Authentification par OTP réussie", response));
    }

    @PostMapping("/mot-de-passe/oublie")
    @Operation(summary = "Demander la réinitialisation du mot de passe par email", description = "Envoie un code OTP à 6 chiffres par email si un compte existe pour cette adresse")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Demande prise en compte"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Format d'email invalide")
    })
    public ResponseEntity<ApiResponse<Void>> demanderReinitialisationMotDePasse(
            @Valid @RequestBody MotDePasseOublieRequest request
    ) {
        authService.demanderReinitialisationMotDePasse(request);
        return ResponseEntity.ok(ApiResponse.success(
                "Si un compte Njangi existe pour cette adresse email, un code de réinitialisation vient d'être envoyé.",
                null
        ));
    }

    @PostMapping("/mot-de-passe/reinitialiser")
    @Operation(summary = "Réinitialiser le mot de passe via code OTP email", description = "Vérifie le code OTP reçu par email et enregistre le nouveau mot de passe chiffré")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Mot de passe réinitialisé avec succès"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Code OTP incorrect, expiré ou mot de passe invalide")
    })
    public ResponseEntity<ApiResponse<Void>> reinitialiserMotDePasse(
            @Valid @RequestBody ReinitialiserMotDePasseRequest request
    ) {
        authService.reinitialiserMotDePasse(request);
        return ResponseEntity.ok(ApiResponse.success("Votre mot de passe a été réinitialisé avec succès.", null));
    }

    @GetMapping({"/moi", "/me"})
    @Operation(summary = "Consulter le profil de l'utilisateur connecté", description = "Récupère les informations de l'utilisateur connecté via l'en-tête X-User-Id ou le token Bearer")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Profil utilisateur trouvé"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<ApiResponse<UtilisateurDto>> moi(
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        UUID effectiveId = resolveUserId(headerUserId, authHeader);
        if (effectiveId == null) {
            throw new IllegalArgumentException("Identifiant utilisateur manquant (en-tête X-User-Id ou Authorization Bearer requis)");
        }

        UtilisateurDto dto = authService.moi(effectiveId);
        return ResponseEntity.ok(ApiResponse.success(dto));
    }

    @PutMapping({"/moi", "/me"})
    @Operation(summary = "Mettre à jour le profil de l'utilisateur connecté", description = "Modifie le prénom, nom, ville, pays et l'URL de photo de l'utilisateur connecté")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Profil mis à jour avec succès"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Données de profil invalides"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    })
    public ResponseEntity<ApiResponse<UtilisateurDto>> mettreAJourMoi(
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @Valid @RequestBody MettreAJourProfilRequest request
    ) {
        UUID effectiveId = resolveUserId(headerUserId, authHeader);
        if (effectiveId == null) {
            throw new IllegalArgumentException("Identifiant utilisateur manquant (en-tête X-User-Id ou Authorization Bearer requis)");
        }

        UtilisateurDto dto = authService.mettreAJourProfil(effectiveId, request);
        return ResponseEntity.ok(ApiResponse.success("Profil mis à jour avec succès", dto));
    }

    @PostMapping("/utilisateurs/batch")
    @Operation(summary = "Résoudre plusieurs profils utilisateurs par IDs", description = "Retourne les informations de profil (prénom, nom, email, téléphone, photo) d'une liste d'utilisateurs Njangi")
    public ResponseEntity<ApiResponse<List<UtilisateurDto>>> utilisateursParIds(
            @RequestBody List<UUID> ids
    ) {
        List<UtilisateurDto> profils = authService.trouverUtilisateursParIds(ids);
        return ResponseEntity.ok(ApiResponse.success(profils));
    }

    @PostMapping({"/valider-token", "/valider"})
    @Operation(summary = "Valider l'authenticité d'un jeton JWT", description = "Contrôle la validité et la signature d'un jeton JWT pour la Gateway ou les microservices tiers")
    public ResponseEntity<ApiResponse<TokenValidationResponse>> validerToken(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam(required = false) String token
    ) {
        String tokenToVerify = (token != null && !token.isBlank()) ? token : authHeader;
        TokenValidationResponse response = authService.validerToken(tokenToVerify);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping({"/social/config", "/sso/config"})
    @Operation(summary = "Configuration publique SSO", description = "Retourne le Google Client ID public et le statut SSO pour les applications Web et Mobile")
    public ResponseEntity<ApiResponse<SsoPublicConfigDto>> ssoConfig() {
        return ResponseEntity.ok(ApiResponse.success(authService.getSsoPublicConfig()));
    }

    @PostMapping({"/social/connexion", "/social/login"})
    @Operation(summary = "Connexion ou inscription via Google ou Facebook", description = "Authentifie un utilisateur avec son compte Google ou Facebook et provisionne le compte automatiquement")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Authentification sociale réussie"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Fournisseur social invalide ou données manquantes")
    })
    public ResponseEntity<ApiResponse<SocialLoginResponse>> connexionSociale(
            @Valid @RequestBody SocialLoginRequest request
    ) {
        SocialLoginResponse response = authService.connexionSociale(request);
        return ResponseEntity.ok(ApiResponse.success("Connexion sociale réussie", response));
    }

    @PostMapping("/social/lier-telephone")
    @Operation(summary = "Lier un numéro de téléphone au compte social", description = "Associe un numéro de téléphone international ou camerounais au compte après connexion Google/Facebook")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Numéro de téléphone lié avec succès"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Numéro invalide, déjà pris ou code OTP requis")
    })
    public ResponseEntity<ApiResponse<LoginResponse>> lierTelephone(
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @Valid @RequestBody LierTelephoneRequest request
    ) {
        UUID effectiveId = resolveUserId(headerUserId, authHeader);
        if (effectiveId == null) {
            throw new IllegalArgumentException("Identifiant utilisateur manquant (veuillez vous authentifier via Google/Facebook d'abord)");
        }

        LoginResponse response = authService.lierTelephone(effectiveId, request);
        return ResponseEntity.ok(ApiResponse.success("Numéro de téléphone lié avec succès", response));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rafraîchir la session via Refresh Token", description = "Émet un nouveau jeton JWT et un nouveau Refresh Token rotatif (F-02d)")
    public ResponseEntity<ApiResponse<LoginResponse>> rafraichirToken(
            @Valid @RequestBody RefreshTokenRequest request
    ) {
        LoginResponse response = authService.rafraichirToken(request);
        return ResponseEntity.ok(ApiResponse.success("Session renouvelée avec succès", response));
    }

    @PostMapping({"/deconnexion", "/logout"})
    @Operation(summary = "Déconnexion et révocation du Refresh Token", description = "Révoque le Refresh Token courant ou toutes les sessions actives de l'utilisateur")
    public ResponseEntity<ApiResponse<Void>> deconnecter(
            @RequestBody(required = false) RefreshTokenRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        UUID effectiveId = resolveUserId(headerUserId, authHeader);
        authService.deconnecter(request != null ? request.refreshToken() : null, effectiveId);
        return ResponseEntity.ok(ApiResponse.success("Déconnexion effectuée", null));
    }

    @PostMapping("/2fa/demander")
    @Operation(summary = "Demander un code OTP 2FA pour opération sensible", description = "Envoie un code OTP à 6 chiffres à l'utilisateur connecté avant un décaissement de pot (F-23b)")
    public ResponseEntity<ApiResponse<Demande2FaResponse>> demanderOtp2Fa(
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody(required = false) Demander2FaRequest request
    ) {
        UUID effectiveId = resolveUserId(headerUserId, authHeader);
        if (effectiveId == null) {
            throw new IllegalArgumentException("Identifiant utilisateur manquant");
        }
        Demande2FaResponse response = authService.demanderOtp2Fa(effectiveId, request);
        return ResponseEntity.ok(ApiResponse.success(
                "Code de sécurité 2FA envoyé par " + response.canal() + " à " + response.destinationMasquee(),
                response
        ));
    }

    @PostMapping("/2fa/verifier")
    @Operation(summary = "Vérifier un code OTP 2FA", description = "Valide un code OTP 2FA à usage unique pour l'utilisateur authentifié (utilisé par ms-finances avant décaissement)")
    public ResponseEntity<ApiResponse<Boolean>> verifierOtp2Fa(
            @RequestHeader(value = "X-User-Id", required = false) UUID headerUserId,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @Valid @RequestBody Verifier2FaRequest request
    ) {
        UUID effectiveId = request.utilisateurId() != null
                ? request.utilisateurId()
                : resolveUserId(headerUserId, authHeader);
        if (effectiveId == null) {
            throw new IllegalArgumentException("Identifiant utilisateur manquant");
        }
        boolean valide = authService.verifierOtp2Fa(effectiveId, request.codeOtp());
        return ResponseEntity.ok(ApiResponse.success("Code 2FA vérifié avec succès", valide));
    }

    private UUID resolveUserId(UUID headerUserId, String authHeader) {
        if (headerUserId != null) {
            return headerUserId;
        }
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return jwtService.extractUserId(authHeader.substring(7));
        }
        return null;
    }
}
