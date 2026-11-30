package com.njangi.identite.application.service;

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
}
