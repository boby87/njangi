package com.njangi.identite.application.service;

import com.njangi.identite.domain.exception.BusinessException;
import com.njangi.identite.domain.model.RefreshToken;
import com.njangi.identite.domain.port.out.RefreshTokenRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepositoryPort repository;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(repository, 7);
    }

    @Test
    @DisplayName("Créer un refresh token persiste uniquement son empreinte SHA-256")
    void testCreerRefreshTokenStockeHashUniquement() {
        UUID userId = UUID.randomUUID();
        when(repository.sauvegarder(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        String rawToken = service.creerRefreshToken(userId);

        assertNotNull(rawToken);
        assertTrue(rawToken.length() >= 32);
        verify(repository).sauvegarder(argThat(rt ->
                rt.getUtilisateurId().equals(userId)
                        && !rt.getTokenHash().equals(rawToken)
                        && rt.getTokenHash().equals(RefreshTokenService.sha256Hex(rawToken))
                        && !rt.isRevoque()
        ));
    }

    @Test
    @DisplayName("Renouveler un refresh token valide le révoque et émet un nouveau jeton (rotation)")
    void testRotationRefreshTokenValide() {
        UUID userId = UUID.randomUUID();
        String raw = "raw-valid-token-value";
        String hash = RefreshTokenService.sha256Hex(raw);
        RefreshToken existing = new RefreshToken(userId, hash, LocalDateTime.now().plusDays(3));

        when(repository.trouverParTokenHash(hash)).thenReturn(Optional.of(existing));
        when(repository.sauvegarder(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        RefreshTokenService.RotatedToken rotated = service.renouvelerEtRotater(raw);

        assertEquals(userId, rotated.utilisateurId());
        assertNotNull(rotated.nouveauRefreshToken());
        assertNotEquals(raw, rotated.nouveauRefreshToken());
        assertTrue(existing.isRevoque());
        assertNotNull(existing.getUtiliseLe());
    }

    @Test
    @DisplayName("Réutilisation d'un refresh token déjà révoqué révoque toutes les sessions de l'utilisateur")
    void testDetectionReutilisationRevoqueToutesSessions() {
        UUID userId = UUID.randomUUID();
        String raw = "already-used-token";
        String hash = RefreshTokenService.sha256Hex(raw);
        RefreshToken existing = new RefreshToken(userId, hash, LocalDateTime.now().plusDays(3));
        existing.revoquerEtMarquerUtilise();

        when(repository.trouverParTokenHash(hash)).thenReturn(Optional.of(existing));

        assertThrows(BusinessException.class, () -> service.renouvelerEtRotater(raw));
        verify(repository).revoquerTousParUtilisateur(userId);
    }

    @Test
    @DisplayName("Refresh token expiré est rejeté et révoqué")
    void testRefreshTokenExpireRejete() {
        UUID userId = UUID.randomUUID();
        String raw = "expired-token";
        String hash = RefreshTokenService.sha256Hex(raw);
        RefreshToken existing = new RefreshToken(userId, hash, LocalDateTime.now().minusMinutes(1));

        when(repository.trouverParTokenHash(hash)).thenReturn(Optional.of(existing));
        when(repository.sauvegarder(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThrows(BusinessException.class, () -> service.renouvelerEtRotater(raw));
        assertTrue(existing.isRevoque());
    }
}
