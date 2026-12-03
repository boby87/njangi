package com.njangi.identite.application.service;

import com.njangi.identite.domain.exception.BusinessException;
import com.njangi.identite.domain.model.RefreshToken;
import com.njangi.identite.domain.port.out.RefreshTokenRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Gestion des Refresh Tokens rotatifs avec détection de réutilisation (F-02d).
 * Le jeton brut n'est jamais persisté : seule son empreinte SHA-256 est stockée en base.
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final int TOKEN_BYTE_LENGTH = 32;

    private final SecureRandom secureRandom = new SecureRandom();
    private final RefreshTokenRepositoryPort repository;
    private final long refreshExpirationDays;

    public RefreshTokenService(
            RefreshTokenRepositoryPort repository,
            @Value("${njangi.jwt.refresh-expiration-days:7}") long refreshExpirationDays
    ) {
        this.repository = repository;
        this.refreshExpirationDays = refreshExpirationDays;
    }

    public record RotatedToken(UUID utilisateurId, String nouveauRefreshToken) {}

    @Transactional
    public String creerRefreshToken(UUID utilisateurId) {
        String rawToken = genererJetonAleatoire();
        String hash = sha256Hex(rawToken);
        LocalDateTime expireLe = LocalDateTime.now().plusDays(refreshExpirationDays);

        RefreshToken entity = new RefreshToken(utilisateurId, hash, expireLe);
        repository.sauvegarder(entity);
        return rawToken;
    }

    @Transactional
    public RotatedToken renouvelerEtRotater(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BusinessException("Refresh token manquant ou invalide.");
        }

        String hash = sha256Hex(rawRefreshToken.trim());
        RefreshToken existing = repository.trouverParTokenHash(hash)
                .orElseThrow(() -> new BusinessException("Session expirée ou refresh token invalide. Veuillez vous reconnecter."));

        if (existing.isRevoque()) {
            // Détection de réutilisation d'un token déjà tourné : révocation globale par précaution
            log.warn("Réutilisation détectée d'un refresh token déjà révoqué pour utilisateur={}. Révocation complète.",
                    existing.getUtilisateurId());
            repository.revoquerTousParUtilisateur(existing.getUtilisateurId());
            throw new BusinessException("Activité suspecte détectée sur la session. Toutes vos sessions ont été révoquées ; veuillez vous reconnecter.");
        }

        if (existing.isExpire()) {
            existing.revoquer();
            repository.sauvegarder(existing);
            throw new BusinessException("Votre session a expiré. Veuillez vous reconnecter.");
        }

        existing.revoquerEtMarquerUtilise();
        repository.sauvegarder(existing);

        String nouveauRawToken = creerRefreshToken(existing.getUtilisateurId());
        return new RotatedToken(existing.getUtilisateurId(), nouveauRawToken);
    }

    @Transactional
    public void revoquer(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = sha256Hex(rawRefreshToken.trim());
        repository.trouverParTokenHash(hash).ifPresent(token -> {
            if (!token.isRevoque()) {
                token.revoquer();
                repository.sauvegarder(token);
            }
        });
    }

    @Transactional
    public void revoquerTous(UUID utilisateurId) {
        if (utilisateurId != null) {
            repository.revoquerTousParUtilisateur(utilisateurId);
        }
    }

    private String genererJetonAleatoire() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algorithme SHA-256 indisponible", e);
        }
    }
}
