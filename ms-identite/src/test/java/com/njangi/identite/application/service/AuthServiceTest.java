package com.njangi.identite.application.service;

import com.njangi.identite.application.dto.*;
import com.njangi.identite.domain.exception.BusinessException;
import com.njangi.identite.domain.model.SocialUserProfile;
import com.njangi.identite.domain.model.StatutUtilisateur;
import com.njangi.identite.domain.model.Utilisateur;
import com.njangi.identite.domain.port.out.IdentiteEventPublisherPort;
import com.njangi.identite.domain.port.out.SocialTokenVerifierPort;
import com.njangi.identite.domain.port.out.UtilisateurRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UtilisateurRepositoryPort utilisateurRepository;
    @Mock
    private OtpService otpService;
    @Mock
    private JwtService jwtService;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private IdentiteEventPublisherPort eventPublisher;
    @Mock
    private SocialTokenVerifierPort socialTokenVerifier;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        lenient().when(refreshTokenService.creerRefreshToken(any(UUID.class))).thenReturn("refresh.token.sample");
        authService = new AuthService(
                utilisateurRepository,
                otpService,
                jwtService,
                refreshTokenService,
                passwordEncoder,
                eventPublisher,
                socialTokenVerifier
        );
    }

    @Test
    @DisplayName("Inscrire un membre avec un numéro international (France / Diaspora)")
    void testInscrireMembreDiaspora() {
        InscriptionRequest request = new InscriptionRequest(
                "+33612345678",
                "diaspora@njangi.cm",
                "Secret123!",
                "Kamga",
                "Eric",
                null,
                "Paris",
                "France"
        );

        when(utilisateurRepository.existeParTelephone("+33612345678")).thenReturn(false);
        when(utilisateurRepository.existeParEmail("diaspora@njangi.cm")).thenReturn(false);
        when(passwordEncoder.encode("Secret123!")).thenReturn("hashed_password");
        when(utilisateurRepository.sauvegarder(any(Utilisateur.class))).thenAnswer(invocation -> {
            Utilisateur u = invocation.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });
        when(jwtService.generateToken(any(Utilisateur.class))).thenReturn("fake.jwt.token");
        when(jwtService.getExpirationInSeconds()).thenReturn(86400L);

        LoginResponse response = authService.inscrire(request);

        assertNotNull(response);
        assertEquals("fake.jwt.token", response.accessToken());
        assertEquals("+33612345678", response.utilisateur().telephone());
        assertEquals("France", response.utilisateur().pays());
        verify(eventPublisher).publishUtilisateurInscrit(any(UUID.class), eq("+33612345678"), eq("diaspora@njangi.cm"), eq("Kamga Eric"));
    }

    @Test
    @DisplayName("Inscrire un membre avec un numéro local camerounais (préfixé automatiquement en +237)")
    void testInscrireMembreLocalCamerounais() {
        InscriptionRequest request = new InscriptionRequest(
                "699123456",
                "local@njangi.cm",
                "Secret123!",
                "Mbarga",
                "Paul",
                null,
                "Douala",
                "Cameroun"
        );

        when(utilisateurRepository.existeParTelephone("+237699123456")).thenReturn(false);
        when(utilisateurRepository.existeParEmail("local@njangi.cm")).thenReturn(false);
        when(passwordEncoder.encode("Secret123!")).thenReturn("hashed_password");
        when(utilisateurRepository.sauvegarder(any(Utilisateur.class))).thenAnswer(invocation -> {
            Utilisateur u = invocation.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });
        when(jwtService.generateToken(any(Utilisateur.class))).thenReturn("fake.jwt.token");
        when(jwtService.getExpirationInSeconds()).thenReturn(86400L);

        LoginResponse response = authService.inscrire(request);

        assertNotNull(response);
        assertEquals("+237699123456", response.utilisateur().telephone());
    }

    @Test
    @DisplayName("Échec d'inscription si le numéro de téléphone existe déjà")
    void testInscrireTelephoneExistant() {
        InscriptionRequest request = new InscriptionRequest(
                "+237699123456",
                "doublon@njangi.cm",
                "Secret123!",
                "Mbarga",
                "Paul",
                null,
                "Douala",
                "Cameroun"
        );

        when(utilisateurRepository.existeParTelephone("+237699123456")).thenReturn(true);

        assertThrows(BusinessException.class, () -> authService.inscrire(request));
        verify(utilisateurRepository, never()).sauvegarder(any());
    }

    @Test
    @DisplayName("Échec de connexion si mot de passe incorrect")
    void testConnexionMotDePasseIncorrect() {
        LoginRequest request = new LoginRequest("+237699123456", "WrongPassword");

        Utilisateur u = new Utilisateur();
        u.setId(UUID.randomUUID());
        u.setTelephone("+237699123456");
        u.setMotDePasseHash("hashed_correct_password");
        u.setStatut(StatutUtilisateur.ACTIF);

        when(utilisateurRepository.trouverParIdentifiant("+237699123456")).thenReturn(Optional.of(u));
        when(passwordEncoder.matches("WrongPassword", "hashed_correct_password")).thenReturn(false);

        assertThrows(BusinessException.class, () -> authService.connexion(request));
    }

    @Test
    @DisplayName("Échec de connexion si le compte est suspendu")
    void testConnexionCompteSuspendu() {
        LoginRequest request = new LoginRequest("+237699123456", "Secret123!");

        Utilisateur u = new Utilisateur();
        u.setId(UUID.randomUUID());
        u.setTelephone("+237699123456");
        u.setMotDePasseHash("hashed_password");
        u.setStatut(StatutUtilisateur.SUSPENDU);

        when(utilisateurRepository.trouverParIdentifiant("+237699123456")).thenReturn(Optional.of(u));
        when(passwordEncoder.matches("Secret123!", "hashed_password")).thenReturn(true);

        assertThrows(BusinessException.class, () -> authService.connexion(request));
    }

    @Test
    @DisplayName("Connexion via Google OIDC vérifié avec création automatique (JIT provisioning)")
    void testConnexionGoogleJitProvisioning() {
        SocialLoginRequest request = new SocialLoginRequest(
                "GOOGLE",
                "signed.google.id.token",
                null,
                null,
                null,
                null,
                null
        );

        SocialUserProfile verifiedProfile = new SocialUserProfile(
                "GOOGLE",
                "google-sub-12345",
                "kamga.google@gmail.com",
                true,
                "Kamga",
                "Eric",
                "https://lh3.googleusercontent.com/photo.jpg"
        );

        when(socialTokenVerifier.verifierEtExtraire(
                eq("GOOGLE"), eq("signed.google.id.token"), isNull(), isNull(), isNull(), isNull(), isNull()
        )).thenReturn(verifiedProfile);
        when(utilisateurRepository.trouverParProviderAuthEtProviderId("GOOGLE", "google-sub-12345")).thenReturn(Optional.empty());
        when(utilisateurRepository.trouverParEmail("kamga.google@gmail.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(any(String.class))).thenReturn("random_hashed_pass");
        when(utilisateurRepository.sauvegarder(any(Utilisateur.class))).thenAnswer(invocation -> {
            Utilisateur u = invocation.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });
        when(jwtService.generateToken(any(Utilisateur.class))).thenReturn("fake.jwt.google.token");
        when(jwtService.getExpirationInSeconds()).thenReturn(86400L);

        SocialLoginResponse response = authService.connexionSociale(request);

        assertNotNull(response);
        assertEquals("fake.jwt.google.token", response.accessToken());
        assertEquals("kamga.google@gmail.com", response.utilisateur().email());
        assertEquals("Kamga", response.utilisateur().nom());
        assertEquals("Eric", response.utilisateur().prenom());
        assertTrue(response.telephoneRequis(), "Le téléphone doit être requis pour un nouvel utilisateur Google");
        verify(eventPublisher).publishUtilisateurInscrit(any(UUID.class), eq("kamga.google@gmail.com"), eq("Kamga Eric"));
        verify(eventPublisher).publishUtilisateurConnecte(any(UUID.class), eq("GOOGLE:google-sub-12345"));
    }

    @Test
    @DisplayName("Connexion Google OIDC ne fusionne pas un compte existant si email_verified=false (anti account-takeover)")
    void testConnexionGoogleEmailNonVerifieNeFusionnePas() {
        SocialLoginRequest request = new SocialLoginRequest("GOOGLE", "unverified.token", null, null, null, null, null);
        SocialUserProfile unverifiedProfile = new SocialUserProfile(
                "GOOGLE", "google-sub-999", "victime@njangi.cm", false, "Test", "User", null
        );

        when(socialTokenVerifier.verifierEtExtraire(
                eq("GOOGLE"), eq("unverified.token"), isNull(), isNull(), isNull(), isNull(), isNull()
        )).thenReturn(unverifiedProfile);
        when(utilisateurRepository.trouverParProviderAuthEtProviderId("GOOGLE", "google-sub-999")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(any(String.class))).thenReturn("hashed");
        when(utilisateurRepository.sauvegarder(any(Utilisateur.class))).thenAnswer(inv -> {
            Utilisateur u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });
        when(jwtService.generateToken(any(Utilisateur.class))).thenReturn("new.jwt");
        when(jwtService.getExpirationInSeconds()).thenReturn(86400L);

        authService.connexionSociale(request);

        verify(utilisateurRepository, never()).trouverParEmail(any());
    }

    @Test
    @DisplayName("Connexion via Facebook avec compte déjà lié et numéro de téléphone présent")
    void testConnexionFacebookCompteExistant() {
        SocialLoginRequest request = new SocialLoginRequest(
                "FACEBOOK",
                "mock_fb_access_token",
                "fb-id-98765",
                "mbarga.fb@njangi.cm",
                "Mbarga",
                "Paul",
                null
        );

        SocialUserProfile verifiedFb = new SocialUserProfile(
                "FACEBOOK", "fb-id-98765", "mbarga.fb@njangi.cm", true, "Mbarga", "Paul", null
        );

        Utilisateur u = new Utilisateur();
        u.setId(UUID.randomUUID());
        u.setProviderAuth("FACEBOOK");
        u.setProviderId("fb-id-98765");
        u.setEmail("mbarga.fb@njangi.cm");
        u.setTelephone("+237699123456");
        u.setStatut(StatutUtilisateur.ACTIF);

        when(socialTokenVerifier.verifierEtExtraire(
                eq("FACEBOOK"), eq("mock_fb_access_token"), eq("fb-id-98765"),
                eq("mbarga.fb@njangi.cm"), eq("Mbarga"), eq("Paul"), isNull()
        )).thenReturn(verifiedFb);
        when(utilisateurRepository.trouverParProviderAuthEtProviderId("FACEBOOK", "fb-id-98765")).thenReturn(Optional.of(u));
        when(jwtService.generateToken(u)).thenReturn("fake.jwt.fb.token");
        when(jwtService.getExpirationInSeconds()).thenReturn(86400L);

        SocialLoginResponse response = authService.connexionSociale(request);

        assertNotNull(response);
        assertEquals("fake.jwt.fb.token", response.accessToken());
        assertFalse(response.telephoneRequis(), "Le téléphone est déjà renseigné, telephoneRequis doit être false");
    }

    @Test
    @DisplayName("Liaison d'un numéro de téléphone avec code OTP valide")
    void testLierTelephoneAvecOtp() {
        UUID userId = UUID.randomUUID();
        Utilisateur u = new Utilisateur();
        u.setId(userId);
        u.setEmail("social@njangi.cm");
        u.setStatut(StatutUtilisateur.ACTIF);

        LierTelephoneRequest request = new LierTelephoneRequest("699123456", "123456");

        when(utilisateurRepository.trouverParId(userId)).thenReturn(Optional.of(u));
        when(utilisateurRepository.trouverParTelephone("+237699123456")).thenReturn(Optional.empty());
        when(otpService.verifierOtp("+237699123456", "123456")).thenReturn(true);
        when(utilisateurRepository.sauvegarder(any(Utilisateur.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwtService.generateToken(any(Utilisateur.class))).thenReturn("linked.jwt.token");
        when(jwtService.getExpirationInSeconds()).thenReturn(86400L);

        LoginResponse response = authService.lierTelephone(userId, request);

        assertEquals("+237699123456", response.utilisateur().telephone());
        assertEquals("linked.jwt.token", response.accessToken());
    }

    @Test
    @DisplayName("Inscrire un membre uniquement par email et mot de passe (sans téléphone)")
    void testInscrireParEmailUniquement() {
        InscriptionRequest request = new InscriptionRequest(
                null,
                "Alice.Mbarga@Njangi.CM",
                "Secret123!",
                "Mbarga",
                "Alice",
                null,
                "Yaoundé",
                "Cameroun"
        );

        when(utilisateurRepository.existeParEmail("alice.mbarga@njangi.cm")).thenReturn(false);
        when(passwordEncoder.encode("Secret123!")).thenReturn("hashed_secret");
        when(utilisateurRepository.sauvegarder(any(Utilisateur.class))).thenAnswer(inv -> {
            Utilisateur u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });
        when(jwtService.generateToken(any(Utilisateur.class))).thenReturn("email.jwt.token");
        when(jwtService.getExpirationInSeconds()).thenReturn(86400L);

        LoginResponse response = authService.inscrire(request);

        assertNotNull(response);
        assertEquals("email.jwt.token", response.accessToken());
        assertNull(response.utilisateur().telephone());
        assertEquals("alice.mbarga@njangi.cm", response.utilisateur().email());
        verify(eventPublisher).publishUtilisateurInscrit(any(UUID.class), eq("alice.mbarga@njangi.cm"), eq("alice.mbarga@njangi.cm"), eq("Mbarga Alice"));
    }

    @Test
    @DisplayName("Échec d'inscription si ni email ni téléphone n'est fourni")
    void testInscrireSansEmailNiTelephone() {
        InscriptionRequest request = new InscriptionRequest(
                " ",
                "",
                "Secret123!",
                "Mbarga",
                "Alice",
                null,
                null,
                null
        );

        assertThrows(BusinessException.class, () -> authService.inscrire(request));
        verify(utilisateurRepository, never()).sauvegarder(any());
    }

    @Test
    @DisplayName("Demande de réinitialisation mot de passe envoie un OTP par email si compte actif")
    void testDemanderReinitialisationMotDePasse() {
        Utilisateur u = new Utilisateur();
        u.setId(UUID.randomUUID());
        u.setEmail("alice@njangi.cm");
        u.setStatut(StatutUtilisateur.ACTIF);

        when(utilisateurRepository.trouverParEmail("alice@njangi.cm")).thenReturn(Optional.of(u));

        authService.demanderReinitialisationMotDePasse(new MotDePasseOublieRequest("Alice@Njangi.cm"));

        verify(otpService).genererEtEnvoyer("alice@njangi.cm", "RESET_MOT_DE_PASSE");
    }

    @Test
    @DisplayName("Demande de réinitialisation pour un email inconnu ne lève pas d'erreur (anti-énumération)")
    void testDemanderReinitialisationEmailInconnuSilencieux() {
        when(utilisateurRepository.trouverParEmail("inconnu@njangi.cm")).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> authService.demanderReinitialisationMotDePasse(new MotDePasseOublieRequest("inconnu@njangi.cm")));
        verify(otpService, never()).genererEtEnvoyer(anyString(), anyString());
    }

    @Test
    @DisplayName("Réinitialisation mot de passe réussie après vérification OTP email")
    void testReinitialiserMotDePasse() {
        Utilisateur u = new Utilisateur();
        u.setId(UUID.randomUUID());
        u.setEmail("alice@njangi.cm");
        u.setStatut(StatutUtilisateur.ACTIF);
        u.setMotDePasseHash("ancien_hash");

        when(otpService.verifierOtp("alice@njangi.cm", "654321")).thenReturn(true);
        when(utilisateurRepository.trouverParEmail("alice@njangi.cm")).thenReturn(Optional.of(u));
        when(passwordEncoder.encode("NouveauPass123!")).thenReturn("nouveau_hash");
        when(utilisateurRepository.sauvegarder(any(Utilisateur.class))).thenAnswer(inv -> inv.getArgument(0));

        authService.reinitialiserMotDePasse(new ReinitialiserMotDePasseRequest("Alice@Njangi.cm", "654321", "NouveauPass123!"));

        assertEquals("nouveau_hash", u.getMotDePasseHash());
        verify(utilisateurRepository).sauvegarder(u);
    }

    @Test
    @DisplayName("Résolution batch des profils utilisateurs par liste d'IDs")
    void testTrouverUtilisateursParIds() {
        UUID id1 = UUID.randomUUID();
        UUID id2 = UUID.randomUUID();

        Utilisateur u1 = new Utilisateur();
        u1.setId(id1);
        u1.setNom("Fokou");
        u1.setPrenom("Ghislain");
        u1.setEmail("ghislain@kopsdev.com");
        u1.setStatut(StatutUtilisateur.ACTIF);

        Utilisateur u2 = new Utilisateur();
        u2.setId(id2);
        u2.setNom("Mbarga");
        u2.setPrenom("Alice");
        u2.setTelephone("+237699123456");
        u2.setStatut(StatutUtilisateur.ACTIF);

        when(utilisateurRepository.trouverParIds(java.util.List.of(id1, id2))).thenReturn(java.util.List.of(u1, u2));

        java.util.List<UtilisateurDto> result = authService.trouverUtilisateursParIds(java.util.List.of(id1, id2));

        assertEquals(2, result.size());
        assertEquals("ghislain@kopsdev.com", result.get(0).email());
        assertEquals("Alice", result.get(1).prenom());
    }

    @Test
    @DisplayName("Mise à jour du profil utilisateur (prénom, nom, ville, pays, photo) et rejet URL non HTTP(S)")
    void testMettreAJourProfil() {
        UUID userId = UUID.randomUUID();
        Utilisateur u = new Utilisateur();
        u.setId(userId);
        u.setPrenom("Ancien");
        u.setNom("Nom");
        u.setStatut(StatutUtilisateur.ACTIF);

        when(utilisateurRepository.trouverParId(userId)).thenReturn(Optional.of(u));
        when(utilisateurRepository.sauvegarder(any(Utilisateur.class))).thenAnswer(inv -> inv.getArgument(0));

        UtilisateurDto updated = authService.mettreAJourProfil(
                userId,
                new MettreAJourProfilRequest("Ghislain", "Fokou", "Douala", "Cameroun", "https://njangi.kopsdev.com/icon-192.png")
        );

        assertEquals("Ghislain", updated.prenom());
        assertEquals("Fokou", updated.nom());
        assertEquals("Douala", updated.ville());
        assertEquals("Cameroun", updated.pays());
        assertEquals("https://njangi.kopsdev.com/icon-192.png", updated.photoUrl());

        assertThrows(IllegalArgumentException.class, () -> authService.mettreAJourProfil(
                userId,
                new MettreAJourProfilRequest("Ghislain", "Fokou", "Douala", "Cameroun", "javascript:alert(1)")
        ));
    }
}
