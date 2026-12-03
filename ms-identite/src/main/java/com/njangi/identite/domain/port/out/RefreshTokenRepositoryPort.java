package com.njangi.identite.domain.port.out;

import com.njangi.identite.domain.model.RefreshToken;

import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepositoryPort {

    RefreshToken sauvegarder(RefreshToken refreshToken);

    Optional<RefreshToken> trouverParTokenHash(String tokenHash);

    void revoquerTousParUtilisateur(UUID utilisateurId);
}
