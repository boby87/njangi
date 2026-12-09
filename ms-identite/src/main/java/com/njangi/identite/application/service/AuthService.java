package com.njangi.identite.application.service;

import com.njangi.identite.application.dto.*;
import com.njangi.identite.domain.exception.BusinessException;
import com.njangi.identite.domain.exception.NotFoundException;
import com.njangi.identite.domain.model.SocialUserProfile;
import com.njangi.identite.domain.model.StatutUtilisateur;
import com.njangi.identite.domain.model.Telephone;
import com.njangi.identite.domain.model.Utilisateur;
import com.njangi.identite.domain.port.out.IdentiteEventPublisherPort;
import com.njangi.identite.domain.port.out.SocialTokenVerifierPort;
import com.njangi.identite.domain.port.out.UtilisateurRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UtilisateurRepositoryPort utilisateurRepository;
    private final OtpService otpService;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;
    private final IdentiteEventPublisherPort eventPublisher;
    private final SocialTokenVerifierPort socialTokenVerifier;

    public AuthService(
            UtilisateurRepositoryPort utilisateurRepository,
            OtpService otpService,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            PasswordEncoder passwordEncoder,
            IdentiteEventPublisherPort eventPublisher,
            SocialTokenVerifierPort socialTokenVerifier
    ) {
        this.utilisateurRepository = utilisateurRepository;
        this.otpService = otpService;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
        this.socialTokenVerifier = socialTokenVerifier;
    }

    @Transactional
    public LoginResponse inscrire(InscriptionRequest request) {
        String telephoneNormalise = (request.telephone() != null && !request.telephone().isBlank())
                ? new Telephone(request.telephone()).numero()
                : null;

        String emailNormalise = (request.email() != null && !request.email().isBlank())
                ? request.email().trim().toLowerCase()
                : null;

        if (telephoneNormalise == null && emailNormalise == null) {
            throw new BusinessException("Veuillez fournir au moins une adresse email ou un numéro de téléphone.");
        }

        if (telephoneNormalise != null && utilisateurRepository.existeParTelephone(telephoneNormalise)) {
            throw new BusinessException("Ce numéro de téléphone est déjà enregistré sur Njangi : " + telephoneNormalise);
        }

        if (emailNormalise != null && utilisateurRepository.existeParEmail(emailNormalise)) {
            throw new BusinessException("Cette adresse email est déjà enregistrée : " + emailNormalise);
        }

        if (Boolean.FALSE.equals(request.cguAcceptees())) {
            throw new BusinessException("Vous devez accepter les CGU et la Politique de confidentialité pour créer un compte Njangi.");
        }

        String motDePasseHash = passwordEncoder.encode(request.motDePasse());

        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setTelephone(telephoneNormalise);
        utilisateur.setEmail(emailNormalise);
        utilisateur.setMotDePasseHash(motDePasseHash);
        utilisateur.setNom(request.nom().trim());
        utilisateur.setPrenom(request.prenom().trim());
        utilisateur.setPhotoUrl(request.photoUrl());
        utilisateur.setVille(request.ville() != null && !request.ville().isBlank() ? request.ville().trim() : null);
        utilisateur.setPays(request.pays() != null && !request.pays().isBlank() ? request.pays().trim() : "Cameroun");
        utilisateur.setStatut(StatutUtilisateur.ACTIF);
        utilisateur.setCguAccepteesLe(LocalDateTime.now());
        utilisateur.setVersionCgu(
                request.versionCgu() != null && !request.versionCgu().isBlank() ? request.versionCgu().trim() : "2026.1"
        );

        Utilisateur saved = utilisateurRepository.sauvegarder(utilisateur);
        String identifiantPrincipal = telephoneNormalise != null ? telephoneNormalise : emailNormalise;
        log.info("Nouvel utilisateur inscrit avec succès : ID={}, Identifiant={}", saved.getId(), identifiantPrincipal);

        eventPublisher.publishUtilisateurInscrit(saved.getId(), identifiantPrincipal, emailNormalise, saved.getNomComplet());

        String token = jwtService.generateToken(saved);
        String refreshToken = refreshTokenService.creerRefreshToken(saved.getId());
        return LoginResponse.of(token, refreshToken, jwtService.getExpirationInSeconds(), toDto(saved));
    }

    @Transactional
    public LoginResponse connexion(LoginRequest request) {
        String identifiant = normaliserIdentifiant(request.identifiant());

        Utilisateur utilisateur = utilisateurRepository.trouverParIdentifiant(identifiant)
                .orElseThrow(() -> new BusinessException("Identifiant ou mot de passe incorrect"));

        if (utilisateur.getMotDePasseHash() == null
                || !passwordEncoder.matches(request.motDePasse(), utilisateur.getMotDePasseHash())) {
            throw new BusinessException("Identifiant ou mot de passe incorrect");
        }

        if (utilisateur.isSuspendu()) {
            throw new BusinessException("Votre compte a été suspendu. Veuillez contacter l'administrateur de votre tontine.");
        }

        log.info("Connexion par mot de passe réussie : ID={}, Identifiant={}", utilisateur.getId(), identifiant);
        eventPublisher.publishUtilisateurConnecte(utilisateur.getId(), identifiant);

        String token = jwtService.generateToken(utilisateur);
        String refreshToken = refreshTokenService.creerRefreshToken(utilisateur.getId());
        return LoginResponse.of(token, refreshToken, jwtService.getExpirationInSeconds(), toDto(utilisateur));
    }

    public void demanderOtp(DemandeOtpRequest request) {
        String identifiant = normaliserIdentifiant(request.identifiant());
        otpService.genererEtEnvoyer(identifiant);
    }

    public void demanderReinitialisationMotDePasse(MotDePasseOublieRequest request) {
        String email = request.email().trim().toLowerCase();
        utilisateurRepository.trouverParEmail(email).ifPresentOrElse(
                utilisateur -> {
                    if (utilisateur.isSuspendu()) {
                        log.warn("Demande de réinitialisation ignorée pour compte suspendu : {}", email);
                        return;
                    }
                    otpService.genererEtEnvoyer(email, "RESET_MOT_DE_PASSE");
                },
                () -> log.info("Demande de réinitialisation reçue pour un email inconnu (réponse générique) : {}", email)
        );
    }

    @Transactional
    public void reinitialiserMotDePasse(ReinitialiserMotDePasseRequest request) {
        String email = request.email().trim().toLowerCase();
        otpService.verifierOtp(email, request.codeOtp());

        Utilisateur utilisateur = utilisateurRepository.trouverParEmail(email)
                .orElseThrow(() -> new BusinessException("Aucun compte Njangi n'est associé à cette adresse email."));

        if (utilisateur.isSuspendu()) {
            throw new BusinessException("Ce compte est suspendu. Veuillez contacter l'administrateur de votre tontine.");
        }

        utilisateur.setMotDePasseHash(passwordEncoder.encode(request.nouveauMotDePasse()));
        utilisateurRepository.sauvegarder(utilisateur);
        refreshTokenService.revoquerTous(utilisateur.getId());
        log.info("Mot de passe réinitialisé avec succès pour ID={}, Email={}", utilisateur.getId(), email);
    }

    @Transactional
    public LoginResponse verifierOtp(OtpVerifyRequest request) {
        String identifiant = normaliserIdentifiant(request.identifiant());

        otpService.verifierOtp(identifiant, request.code());

        final String finalIdentifiant = identifiant;
        Utilisateur utilisateur = utilisateurRepository.trouverParIdentifiant(finalIdentifiant)
                .orElseGet(() -> {
                    Utilisateur nouveau = new Utilisateur();
                    if (finalIdentifiant.contains("@")) {
                        nouveau.setEmail(finalIdentifiant);
                    } else {
                        nouveau.setTelephone(finalIdentifiant);
                    }
                    nouveau.setNom("Membre");
                    nouveau.setPrenom("Njangi");
                    nouveau.setPays("Cameroun");
                    nouveau.setMotDePasseHash(passwordEncoder.encode(UUID.randomUUID().toString()));
                    nouveau.setStatut(StatutUtilisateur.ACTIF);
                    return utilisateurRepository.sauvegarder(nouveau);
                });

        if (utilisateur.getStatut() == StatutUtilisateur.EN_ATTENTE_VERIFICATION) {
            utilisateur.setStatut(StatutUtilisateur.ACTIF);
            utilisateur = utilisateurRepository.sauvegarder(utilisateur);
        }

        if (utilisateur.isSuspendu()) {
            throw new BusinessException("Ce compte est suspendu.");
        }

        log.info("Connexion par OTP réussie : ID={}, Identifiant={}", utilisateur.getId(), finalIdentifiant);
        eventPublisher.publishUtilisateurConnecte(utilisateur.getId(), finalIdentifiant);

        String token = jwtService.generateToken(utilisateur);
        String refreshToken = refreshTokenService.creerRefreshToken(utilisateur.getId());
        return LoginResponse.of(token, refreshToken, jwtService.getExpirationInSeconds(), toDto(utilisateur));
    }

    @Transactional(readOnly = true)
    public UtilisateurDto moi(UUID userId) {
        Utilisateur u = utilisateurRepository.trouverParId(userId)
                .orElseThrow(() -> new NotFoundException("Utilisateur introuvable avec l'ID : " + userId));
        return toDto(u);
    }

    @Transactional
    public UtilisateurDto mettreAJourProfil(UUID userId, MettreAJourProfilRequest request) {
        Utilisateur u = utilisateurRepository.trouverParId(userId)
                .orElseThrow(() -> new NotFoundException("Utilisateur introuvable avec l'ID : " + userId));

        if (u.isSuspendu()) {
            throw new BusinessException("Ce compte est suspendu.");
        }

        String prenom = request.prenom() != null ? request.prenom().trim() : "";
        String nom = request.nom() != null ? request.nom().trim() : "";
        if (prenom.isBlank() || nom.isBlank()) {
            throw new IllegalArgumentException("Le prénom et le nom sont obligatoires.");
        }

        String photoUrl = request.photoUrl() != null ? request.photoUrl().trim() : "";
        if (!photoUrl.isEmpty() && !photoUrl.startsWith("https://") && !photoUrl.startsWith("http://")) {
            throw new IllegalArgumentException("L'URL de la photo doit commencer par https:// ou http://.");
        }

        u.setPrenom(prenom);
        u.setNom(nom);
        u.setVille(request.ville() != null && !request.ville().isBlank() ? request.ville().trim() : null);
        u.setPays(request.pays() != null && !request.pays().isBlank() ? request.pays().trim() : null);
        u.setPhotoUrl(photoUrl.isEmpty() ? null : photoUrl);
        u.setModifieLe(LocalDateTime.now());

        Utilisateur saved = utilisateurRepository.sauvegarder(u);
        log.info("Profil utilisateur mis à jour : ID={}, NomComplet={}", saved.getId(), saved.getNomComplet());
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<UtilisateurDto> trouverUtilisateursParIds(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return utilisateurRepository.trouverParIds(ids).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public TokenValidationResponse validerToken(String token) {
        String cleanToken = token != null && token.startsWith("Bearer ") ? token.substring(7) : token;
        if (cleanToken == null || !jwtService.isTokenValid(cleanToken)) {
            return TokenValidationResponse.invalid("Jeton expiré ou invalide");
        }

        try {
            UUID userId = jwtService.extractUserId(cleanToken);
            Utilisateur u = utilisateurRepository.trouverParId(userId).orElse(null);
            if (u == null || u.isSuspendu()) {
                return TokenValidationResponse.invalid("Utilisateur inactif ou introuvable");
            }
            return TokenValidationResponse.valid(u.getId(), u.getTelephone(), u.getEmail(), u.getNomComplet());
        } catch (Exception ex) {
            return TokenValidationResponse.invalid("Erreur de décodage du jeton : " + ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public SsoPublicConfigDto getSsoPublicConfig() {
        return new SsoPublicConfigDto(
                socialTokenVerifier.isGoogleConfigured(),
                socialTokenVerifier.getPrimaryGoogleClientId(),
                socialTokenVerifier.isDevFallbackEnabled(),
                socialTokenVerifier.isAppleConfigured(),
                socialTokenVerifier.getPrimaryAppleClientId(),
                socialTokenVerifier.isFacebookConfigured(),
                socialTokenVerifier.getFacebookAppId()
        );
    }

    @Transactional
    public SocialLoginResponse connexionSociale(SocialLoginRequest request) {
        // 0. Vérification cryptographique du jeton auprès du fournisseur SSO (Google OIDC JWKS)
        SocialUserProfile verified = socialTokenVerifier.verifierEtExtraire(
                request.provider(),
                request.token(),
                request.providerId(),
                request.email(),
                request.nom(),
                request.prenom(),
                request.photoUrl()
        );

        String provider = verified.provider();
        String providerId = verified.providerId();
        String email = verified.email();

        // 1. Chercher par providerAuth + providerId (identifiant immuable 'sub')
        Utilisateur utilisateur = utilisateurRepository.trouverParProviderAuthEtProviderId(provider, providerId)
                .orElse(null);

        // 2. Si non trouvé, lier au compte existant par email UNIQUEMENT si l'email est vérifié par le fournisseur (anti account-takeover)
        if (utilisateur == null && email != null && verified.emailVerified()) {
            utilisateur = utilisateurRepository.trouverParEmail(email).orElse(null);
            if (utilisateur != null) {
                utilisateur.setProviderAuth(provider);
                utilisateur.setProviderId(providerId);
                if (verified.photoUrl() != null && (utilisateur.getPhotoUrl() == null || utilisateur.getPhotoUrl().isBlank())) {
                    utilisateur.setPhotoUrl(verified.photoUrl());
                }
                utilisateur = utilisateurRepository.sauvegarder(utilisateur);
                log.info("Compte existant par email vérifié lié avec succès au profil SSO {} : ID={}", provider, utilisateur.getId());
            }
        }

        // 3. Si toujours non trouvé, création automatique (JIT provisioning) depuis les claims certifiés
        if (utilisateur == null) {
            utilisateur = new Utilisateur();
            utilisateur.setProviderAuth(provider);
            utilisateur.setProviderId(providerId);
            utilisateur.setEmail(email);
            utilisateur.setNom(verified.nom());
            utilisateur.setPrenom(verified.prenom());
            utilisateur.setPhotoUrl(verified.photoUrl());
            utilisateur.setStatut(StatutUtilisateur.ACTIF);
            utilisateur.setPays("Cameroun");
            utilisateur.setMotDePasseHash(passwordEncoder.encode(UUID.randomUUID().toString()));
            utilisateur = utilisateurRepository.sauvegarder(utilisateur);
            log.info("Nouveau compte SSO créé avec succès via {} : ID={}", provider, utilisateur.getId());
            eventPublisher.publishUtilisateurInscrit(
                    utilisateur.getId(),
                    email != null ? email : providerId,
                    utilisateur.getNomComplet()
            );
        }

        if (utilisateur.isSuspendu()) {
            throw new BusinessException("Ce compte est suspendu. Veuillez contacter l'administrateur de votre tontine.");
        }

        eventPublisher.publishUtilisateurConnecte(utilisateur.getId(), provider + ":" + providerId);

        boolean telephoneRequis = utilisateur.needsTelephone();
        String token = jwtService.generateToken(utilisateur);
        String refreshToken = refreshTokenService.creerRefreshToken(utilisateur.getId());

        return SocialLoginResponse.of(token, refreshToken, jwtService.getExpirationInSeconds(), toDto(utilisateur), telephoneRequis);
    }

    @Transactional
    public LoginResponse lierTelephone(UUID userId, LierTelephoneRequest request) {
        Utilisateur utilisateur = utilisateurRepository.trouverParId(userId)
                .orElseThrow(() -> new NotFoundException("Utilisateur introuvable avec l'ID : " + userId));

        String telephoneNormalise = new Telephone(request.telephone()).numero();

        utilisateurRepository.trouverParTelephone(telephoneNormalise).ifPresent(autre -> {
            if (!autre.getId().equals(userId)) {
                throw new BusinessException("Ce numéro de téléphone est déjà associé à un autre compte Njangi : " + telephoneNormalise);
            }
        });

        if (request.codeOtp() != null && !request.codeOtp().isBlank()) {
            otpService.verifierOtp(telephoneNormalise, request.codeOtp());
        } else {
            otpService.genererEtEnvoyer(telephoneNormalise);
            throw new BusinessException(
                    "Un code OTP de confirmation a été envoyé au " + telephoneNormalise + ". Veuillez fournir le code pour finaliser la liaison."
            );
        }

        utilisateur.setTelephone(telephoneNormalise);
        Utilisateur saved = utilisateurRepository.sauvegarder(utilisateur);
        log.info("Numéro de téléphone {} lié avec succès au compte social ID={}", telephoneNormalise, userId);

        String token = jwtService.generateToken(saved);
        String refreshToken = refreshTokenService.creerRefreshToken(saved.getId());
        return LoginResponse.of(token, refreshToken, jwtService.getExpirationInSeconds(), toDto(saved));
    }

    @Transactional
    public LoginResponse rafraichirToken(RefreshTokenRequest request) {
        RefreshTokenService.RotatedToken rotated = refreshTokenService.renouvelerEtRotater(request.refreshToken());
        Utilisateur utilisateur = utilisateurRepository.trouverParId(rotated.utilisateurId())
                .orElseThrow(() -> new BusinessException("Compte introuvable. Veuillez vous reconnecter."));

        if (utilisateur.isSuspendu()) {
            refreshTokenService.revoquerTous(utilisateur.getId());
            throw new BusinessException("Votre compte a été suspendu. Session révoquée.");
        }

        String nouveauAccessToken = jwtService.generateToken(utilisateur);
        log.info("Session rafraîchie avec rotation de Refresh Token pour ID={}", utilisateur.getId());
        return LoginResponse.of(
                nouveauAccessToken,
                rotated.nouveauRefreshToken(),
                jwtService.getExpirationInSeconds(),
                toDto(utilisateur)
        );
    }

    @Transactional
    public void deconnecter(String refreshToken, UUID userId) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            refreshTokenService.revoquer(refreshToken);
        } else if (userId != null) {
            refreshTokenService.revoquerTous(userId);
        }
    }

    @Transactional
    public Demande2FaResponse demanderOtp2Fa(UUID userId, Demander2FaRequest request) {
        Utilisateur utilisateur = utilisateurRepository.trouverParId(userId)
                .orElseThrow(() -> new NotFoundException("Utilisateur introuvable avec l'ID : " + userId));

        if (utilisateur.isSuspendu()) {
            throw new BusinessException("Ce compte est suspendu.");
        }

        String motif = (request != null && request.motif() != null && !request.motif().isBlank())
                ? request.motif().trim().toUpperCase()
                : "DECAISSEMENT_POT";
        String canalSouhaite = (request != null && request.canal() != null) ? request.canal().trim().toUpperCase() : "";

        boolean choisirSms = "SMS".equals(canalSouhaite)
                && utilisateur.getTelephone() != null && !utilisateur.getTelephone().isBlank();
        boolean hasEmail = utilisateur.getEmail() != null && !utilisateur.getEmail().isBlank();
        boolean hasPhone = utilisateur.getTelephone() != null && !utilisateur.getTelephone().isBlank();

        String destination;
        String canalEffectif;
        if (choisirSms || (!hasEmail && hasPhone)) {
            destination = utilisateur.getTelephone();
            canalEffectif = "SMS";
        } else if (hasEmail) {
            destination = utilisateur.getEmail();
            canalEffectif = "EMAIL";
        } else {
            throw new BusinessException("Aucun email ou numéro de téléphone enregistré pour recevoir un code 2FA.");
        }

        otpService.genererEtEnvoyer(destination, "2FA_" + motif);
        return new Demande2FaResponse(canalEffectif, masquerDestination(destination), otpService.getExpirationMinutes());
    }

    @Transactional
    public boolean verifierOtp2Fa(UUID userId, String codeOtp) {
        if (codeOtp == null || codeOtp.isBlank()) {
            throw new BusinessException("Le code OTP 2FA est obligatoire pour valider cette opération sensible.");
        }
        Utilisateur utilisateur = utilisateurRepository.trouverParId(userId)
                .orElseThrow(() -> new NotFoundException("Utilisateur introuvable avec l'ID : " + userId));

        if (utilisateur.isSuspendu()) {
            throw new BusinessException("Ce compte est suspendu.");
        }

        String email = utilisateur.getEmail();
        String telephone = utilisateur.getTelephone();

        IllegalArgumentException premiereErreur = null;
        if (email != null && !email.isBlank()) {
            try {
                return otpService.verifierOtp(email, codeOtp);
            } catch (IllegalArgumentException ex) {
                premiereErreur = ex;
            }
        }
        if (telephone != null && !telephone.isBlank()) {
            try {
                return otpService.verifierOtp(telephone, codeOtp);
            } catch (IllegalArgumentException ex) {
                throw new BusinessException(ex.getMessage());
            }
        }
        throw new BusinessException(premiereErreur != null
                ? premiereErreur.getMessage()
                : "Aucun code OTP 2FA valide trouvé pour votre compte.");
    }

    private String masquerDestination(String destination) {
        if (destination == null || destination.isBlank()) {
            return "***";
        }
        if (destination.contains("@")) {
            int at = destination.indexOf('@');
            String prefix = at > 2 ? destination.substring(0, 2) : destination.substring(0, 1);
            return prefix + "***" + destination.substring(at);
        }
        if (destination.length() > 6) {
            return destination.substring(0, 4) + "****" + destination.substring(destination.length() - 2);
        }
        return "***";
    }

    private String normaliserIdentifiant(String identifiant) {
        String trimmed = identifiant.trim();
        if (Telephone.isTelephonePattern(trimmed)) {
            return new Telephone(trimmed).numero();
        }
        return trimmed.toLowerCase();
    }

    public UtilisateurDto toDto(Utilisateur u) {
        return new UtilisateurDto(
                u.getId(),
                u.getTelephone(),
                u.getEmail(),
                u.getNom(),
                u.getPrenom(),
                u.getPhotoUrl(),
                u.getVille(),
                u.getPays(),
                u.getStatut() != null ? u.getStatut().name() : StatutUtilisateur.ACTIF.name(),
                u.getCreeLe() != null ? u.getCreeLe() : LocalDateTime.now()
        );
    }
}
