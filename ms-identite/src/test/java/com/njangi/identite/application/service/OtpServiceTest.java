package com.njangi.identite.application.service;

import com.njangi.identite.domain.exception.TooManyRequestsException;
import com.njangi.identite.domain.model.TokenOtp;
import com.njangi.identite.domain.port.out.IdentiteEventPublisherPort;
import com.njangi.identite.domain.port.out.TokenOtpRepositoryPort;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OtpServiceTest {

    @Mock
    private TokenOtpRepositoryPort tokenOtpRepository;

    @Mock
    private IdentiteEventPublisherPort eventPublisher;

    @Test
    @DisplayName("Le code OTP de dev 123456 est refusé lorsque allowDevCode=false")
    void testDevCodeRefuseEnProduction() {
        OtpService otpService = new OtpService(tokenOtpRepository, eventPublisher, 5, false);
        when(tokenOtpRepository.trouverDernierNonUtiliseParIdentifiant("alice@njangi.cm"))
                .thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> otpService.verifierOtp("alice@njangi.cm", "123456"));
    }

    @Test
    @DisplayName("Le code OTP de dev 123456 est accepté lorsque allowDevCode=true")
    void testDevCodeAccepteEnDev() {
        OtpService otpService = new OtpService(tokenOtpRepository, eventPublisher, 5, true);

        assertTrue(otpService.verifierOtp("alice@njangi.cm", "123456"));
        verifyNoInteractions(tokenOtpRepository);
    }

    @Test
    @DisplayName("Génération et vérification d'un vrai code OTP par email")
    void testGenererEtVerifierOtpReel() {
        OtpService otpService = new OtpService(tokenOtpRepository, eventPublisher, 5, false);

        String code = otpService.genererEtEnvoyer("alice@njangi.cm", "RESET_MOT_DE_PASSE");

        assertNotNull(code);
        assertEquals(6, code.length());
        verify(tokenOtpRepository).sauvegarder(any(TokenOtp.class));
        verify(eventPublisher).publishOtpDemande("alice@njangi.cm", code, "RESET_MOT_DE_PASSE");

        TokenOtp saved = new TokenOtp("alice@njangi.cm", code, LocalDateTime.now().plusMinutes(5));
        when(tokenOtpRepository.trouverDernierNonUtiliseParIdentifiant("alice@njangi.cm"))
                .thenReturn(Optional.of(saved));

        assertTrue(otpService.verifierOtp("alice@njangi.cm", code));
        assertTrue(saved.isUtilise());
        verify(tokenOtpRepository, times(2)).sauvegarder(any(TokenOtp.class));
    }

    @Test
    @DisplayName("Bloque le spam de demandes OTP sur le même identifiant (cooldown & quota)")
    void testAntiSpamDemandeOtpParIdentifiant() {
        OtpService otpService = new OtpService(tokenOtpRepository, eventPublisher, 5, false, 60L, 3, 10L, 5);

        otpService.genererEtEnvoyer("+237697051625", "CONNEXION");

        TooManyRequestsException ex = assertThrows(
                TooManyRequestsException.class,
                () -> otpService.genererEtEnvoyer("+237697051625", "CONNEXION")
        );
        assertTrue(ex.getRetryAfterSeconds() >= 1);
        verify(eventPublisher, times(1)).publishOtpDemande(eq("+237697051625"), any(), eq("CONNEXION"));
    }

    @Test
    @DisplayName("Invalide le code OTP après 5 tentatives incorrectes (anti brute-force)")
    void testInvalidationApres5EchecsOtp() {
        OtpService otpService = new OtpService(tokenOtpRepository, eventPublisher, 5, false, 0L, 10, 10L, 5);
        TokenOtp saved = new TokenOtp("+237697051625", "654321", LocalDateTime.now().plusMinutes(5));
        when(tokenOtpRepository.trouverDernierNonUtiliseParIdentifiant("+237697051625"))
                .thenReturn(Optional.of(saved));

        for (int i = 0; i < 4; i++) {
            assertThrows(IllegalArgumentException.class, () -> otpService.verifierOtp("+237697051625", "000000"));
            assertFalse(saved.isUtilise());
        }

        assertThrows(TooManyRequestsException.class, () -> otpService.verifierOtp("+237697051625", "000000"));
        assertTrue(saved.isUtilise());
        verify(tokenOtpRepository, times(1)).sauvegarder(saved);
    }
}
