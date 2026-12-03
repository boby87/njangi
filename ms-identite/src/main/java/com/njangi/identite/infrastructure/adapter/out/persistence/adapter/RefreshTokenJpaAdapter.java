package com.njangi.identite.infrastructure.adapter.out.persistence.adapter;

import com.njangi.identite.domain.model.RefreshToken;
import com.njangi.identite.domain.port.out.RefreshTokenRepositoryPort;
import com.njangi.identite.infrastructure.adapter.out.persistence.entity.RefreshTokenJpaEntity;
import com.njangi.identite.infrastructure.adapter.out.persistence.repository.SpringDataRefreshTokenRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class RefreshTokenJpaAdapter implements RefreshTokenRepositoryPort {

    private final SpringDataRefreshTokenRepository repository;

    public RefreshTokenJpaAdapter(SpringDataRefreshTokenRepository repository) {
        this.repository = repository;
    }

    @Override
    public RefreshToken sauvegarder(RefreshToken token) {
        RefreshTokenJpaEntity entity = toEntity(token);
        return toDomain(repository.save(entity));
    }

    @Override
    public Optional<RefreshToken> trouverParTokenHash(String tokenHash) {
        return repository.findByTokenHash(tokenHash).map(this::toDomain);
    }

    @Override
    public void revoquerTousParUtilisateur(UUID utilisateurId) {
        repository.revokeAllByUtilisateurId(utilisateurId);
    }

    private RefreshTokenJpaEntity toEntity(RefreshToken domain) {
        RefreshTokenJpaEntity entity = new RefreshTokenJpaEntity();
        entity.setId(domain.getId());
        entity.setUtilisateurId(domain.getUtilisateurId());
        entity.setTokenHash(domain.getTokenHash());
        entity.setExpireLe(domain.getExpireLe());
        entity.setRevoque(domain.isRevoque());
        entity.setCreeLe(domain.getCreeLe());
        entity.setUtiliseLe(domain.getUtiliseLe());
        return entity;
    }

    private RefreshToken toDomain(RefreshTokenJpaEntity entity) {
        RefreshToken domain = new RefreshToken();
        domain.setId(entity.getId());
        domain.setUtilisateurId(entity.getUtilisateurId());
        domain.setTokenHash(entity.getTokenHash());
        domain.setExpireLe(entity.getExpireLe());
        domain.setRevoque(entity.isRevoque());
        domain.setCreeLe(entity.getCreeLe());
        domain.setUtiliseLe(entity.getUtiliseLe());
        return domain;
    }
}
